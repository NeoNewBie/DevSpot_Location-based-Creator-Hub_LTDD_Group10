using System.Security.Cryptography;
using System.Text;
using System.ComponentModel.DataAnnotations;
using Microsoft.AspNetCore.RateLimiting;
using Microsoft.Data.SqlClient;

var builder = WebApplication.CreateBuilder(args);
builder.Services.AddRateLimiter(options =>
{
    options.AddFixedWindowLimiter("login", limiter =>
    {
        limiter.PermitLimit = 5;
        limiter.Window = TimeSpan.FromMinutes(1);
        limiter.QueueLimit = 0;
    });
    options.AddFixedWindowLimiter("register", limiter =>
    {
        limiter.PermitLimit = 3;
        limiter.Window = TimeSpan.FromMinutes(1);
        limiter.QueueLimit = 0;
    });
});

var app = builder.Build();
app.UseRateLimiter();

app.MapGet("/api/health/db", async (IConfiguration configuration, CancellationToken cancellationToken) =>
{
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString))
    {
        return Results.Problem(
            title: "SQL Server connection is not configured.",
            statusCode: StatusCodes.Status503ServiceUnavailable);
    }

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand("SELECT DB_NAME()", connection);
        var databaseName = (string?)await command.ExecuteScalarAsync(cancellationToken);

        return Results.Ok(new DatabaseHealthResponse("connected", databaseName));
    }
    catch (SqlException)
    {
        return Results.Problem(
            title: "Could not connect to SQL Server. Check the API connection settings and SQL Server service.",
            statusCode: StatusCodes.Status503ServiceUnavailable);
    }
})
.WithName("CheckDatabaseConnection");

app.MapPost("/api/auth/login", async (
    LoginRequest request,
    IConfiguration configuration,
    ILogger<Program> logger,
    CancellationToken cancellationToken) =>
{
    if (string.IsNullOrWhiteSpace(request.Email) || string.IsNullOrEmpty(request.Password))
    {
        return Results.BadRequest(new ErrorResponse("Email and password are required."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString))
    {
        return Results.Problem(
            title: "SQL Server connection is not configured.",
            statusCode: StatusCodes.Status503ServiceUnavailable);
    }

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT UserId, Email, FullName, Role, CONVERT(VARCHAR(256), PasswordHash)
            FROM dbo.Users
            WHERE Email = @Email AND IsActive = 1
            """,
            connection);
        command.Parameters.Add("@Email", System.Data.SqlDbType.NVarChar, 254).Value = request.Email.Trim();

        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken))
        {
            return Results.Unauthorized();
        }

        var passwordHash = reader.IsDBNull(4) ? null : reader.GetString(4);
        if (passwordHash is null || !DemoPasswordHasher.Verify(request.Password, passwordHash))
        {
            return Results.Unauthorized();
        }

        return Results.Ok(new LoginResponse(
            reader.GetInt32(0),
            reader.GetString(1),
            reader.GetString(2),
            reader.GetString(3)));
    }
    catch (SqlException exception)
    {
        logger.LogError(exception, "SQL Server login query failed.");
        return Results.Problem(
            title: "Could not reach the DevSpot database.",
            statusCode: StatusCodes.Status503ServiceUnavailable);
    }
})
.RequireRateLimiting("login")
.WithName("Login");

app.MapPost("/api/auth/register", async (
    RegisterRequest request,
    IConfiguration configuration,
    ILogger<Program> logger,
    CancellationToken cancellationToken) =>
{
    var email = request.Email?.Trim().ToLowerInvariant();
    var password = request.Password;
    var fullName = request.FullName?.Trim();
    var role = request.Role?.Trim();
    var companyName = request.CompanyName?.Trim();
    var githubUrl = request.GithubUrl?.Trim();

    if (string.IsNullOrWhiteSpace(email) ||
        email.Length > 254 ||
        !new EmailAddressAttribute().IsValid(email) ||
        string.IsNullOrWhiteSpace(password) ||
        password.Length is < 8 or > 128 ||
        string.IsNullOrWhiteSpace(fullName) ||
        fullName.Length > 120 ||
        role is not ("Creator" or "Recruiter"))
    {
        return Results.BadRequest(new ErrorResponse("Registration details are invalid."));
    }

    if (role == "Creator" && githubUrl?.Length > 500)
    {
        return Results.BadRequest(new ErrorResponse("The profile URL is too long."));
    }

    if (role == "Recruiter" &&
        (string.IsNullOrWhiteSpace(companyName) || companyName.Length > 150))
    {
        return Results.BadRequest(new ErrorResponse("A valid company name is required."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString))
    {
        return Results.Problem(
            title: "SQL Server connection is not configured.",
            statusCode: StatusCodes.Status503ServiceUnavailable);
    }

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var transaction = connection.BeginTransaction();

        var passwordHash = Encoding.ASCII.GetBytes(DemoPasswordHasher.Hash(password));
        int userId;
        await using (var userCommand = new SqlCommand(
            """
            INSERT INTO dbo.Users (Email, FullName, Role, PasswordHash)
            OUTPUT INSERTED.UserId
            VALUES (@Email, @FullName, @Role, @PasswordHash)
            """,
            connection,
            transaction))
        {
            userCommand.Parameters.Add("@Email", System.Data.SqlDbType.NVarChar, 254).Value = email;
            userCommand.Parameters.Add("@FullName", System.Data.SqlDbType.NVarChar, 120).Value = fullName;
            userCommand.Parameters.Add("@Role", System.Data.SqlDbType.VarChar, 20).Value = role;
            userCommand.Parameters.Add("@PasswordHash", System.Data.SqlDbType.VarBinary, 256).Value = passwordHash;
            userId = (int)(await userCommand.ExecuteScalarAsync(cancellationToken)
                ?? throw new InvalidOperationException("The created account did not return a user ID."));
        }

        if (role == "Creator")
        {
            await using var profileCommand = new SqlCommand(
                """
                INSERT INTO dbo.CreatorProfiles (UserId, Username, GithubUrl)
                VALUES (@UserId, @Username, @GithubUrl)
                """,
                connection,
                transaction);
            profileCommand.Parameters.Add("@UserId", System.Data.SqlDbType.Int).Value = userId;
            profileCommand.Parameters.Add("@Username", System.Data.SqlDbType.NVarChar, 50).Value = $"creator_{userId}";
            profileCommand.Parameters.Add("@GithubUrl", System.Data.SqlDbType.NVarChar, 500).Value =
                string.IsNullOrWhiteSpace(githubUrl) ? DBNull.Value : githubUrl;
            await profileCommand.ExecuteNonQueryAsync(cancellationToken);
        }
        else
        {
            int companyId;
            await using (var companyCommand = new SqlCommand(
                "SELECT CompanyId FROM dbo.Companies WHERE CompanyName = @CompanyName",
                connection,
                transaction))
            {
                companyCommand.Parameters.Add("@CompanyName", System.Data.SqlDbType.NVarChar, 150).Value = companyName!;
                var existingCompanyId = await companyCommand.ExecuteScalarAsync(cancellationToken);
                if (existingCompanyId is int existingId)
                {
                    companyId = existingId;
                }
                else
                {
                    await using var insertCompanyCommand = new SqlCommand(
                        """
                        INSERT INTO dbo.Companies (CompanyName)
                        OUTPUT INSERTED.CompanyId
                        VALUES (@CompanyName)
                        """,
                        connection,
                        transaction);
                    insertCompanyCommand.Parameters.Add("@CompanyName", System.Data.SqlDbType.NVarChar, 150).Value = companyName!;
                    companyId = (int)(await insertCompanyCommand.ExecuteScalarAsync(cancellationToken)
                        ?? throw new InvalidOperationException("The created company did not return an ID."));
                }
            }

            await using var recruiterCommand = new SqlCommand(
                """
                INSERT INTO dbo.RecruiterProfiles (UserId, CompanyId, Position)
                VALUES (@UserId, @CompanyId, @Position)
                """,
                connection,
                transaction);
            recruiterCommand.Parameters.Add("@UserId", System.Data.SqlDbType.Int).Value = userId;
            recruiterCommand.Parameters.Add("@CompanyId", System.Data.SqlDbType.Int).Value = companyId;
            recruiterCommand.Parameters.Add("@Position", System.Data.SqlDbType.NVarChar, 100).Value = "Recruiter";
            await recruiterCommand.ExecuteNonQueryAsync(cancellationToken);
        }

        await transaction.CommitAsync(cancellationToken);
        return Results.Ok(new LoginResponse(userId, email, fullName, role));
    }
    catch (SqlException exception) when (exception.Number is 2601 or 2627)
    {
        return Results.Conflict(new ErrorResponse(
            "The email or company name already exists. Verify the details and try again."));
    }
    catch (SqlException exception)
    {
        logger.LogError(exception, "SQL Server registration transaction failed.");
        return Results.Problem(
            title: "Could not create the account in the DevSpot database.",
            statusCode: StatusCodes.Status503ServiceUnavailable);
    }
})
.RequireRateLimiting("register")
.WithName("Register");

app.MapGet("/api/messages/{userId:int}", async (
    int userId,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT MessageId, SenderId, ReceiverId, Content, IsRead, SentAt
            FROM dbo.Messages
            WHERE SenderId = @UserId OR ReceiverId = @UserId
            ORDER BY SentAt DESC
            """,
            connection);
        command.Parameters.Add("@UserId", System.Data.SqlDbType.Int).Value = userId;

        var messages = new List<MessageDto>();
        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        while (await reader.ReadAsync(cancellationToken))
        {
            messages.Add(new MessageDto(
                reader.GetInt64(0),
                reader.GetInt32(1),
                reader.GetInt32(2),
                reader.GetString(3),
                reader.GetBoolean(4),
                reader.GetDateTime(5)
            ));
        }
        return Results.Ok(messages);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve messages.", statusCode: 503);
    }
}).WithName("GetUserMessages");

app.MapPost("/api/messages", async (
    SendMessageRequest request,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (request.SenderId <= 0 || request.ReceiverId <= 0 || string.IsNullOrWhiteSpace(request.Content))
    {
        return Results.BadRequest(new ErrorResponse("SenderId, ReceiverId, and Content are required."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            INSERT INTO dbo.Messages (SenderId, ReceiverId, Content)
            OUTPUT INSERTED.MessageId, INSERTED.SentAt
            VALUES (@SenderId, @ReceiverId, @Content)
            """,
            connection);
        command.Parameters.Add("@SenderId", System.Data.SqlDbType.Int).Value = request.SenderId;
        command.Parameters.Add("@ReceiverId", System.Data.SqlDbType.Int).Value = request.ReceiverId;
        command.Parameters.Add("@Content", System.Data.SqlDbType.NVarChar, 2000).Value = request.Content.Trim();

        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken)) return Results.Problem("Failed to send message.", statusCode: 500);

        long messageId = reader.GetInt64(0);
        DateTime sentAt = reader.GetDateTime(1);

        var msg = new MessageDto(messageId, request.SenderId, request.ReceiverId, request.Content.Trim(), false, sentAt);
        return Results.Created($"/api/messages/{messageId}", msg);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not send message.", statusCode: 503);
    }
}).WithName("SendMessage");

app.MapGet("/api/interviews/user/{userId:int}", async (
    int userId,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT InvitationId, RecruiterId, CreatorId, ProjectId, ScheduledAt, Location, SalaryOffer, Note, Status, CreatedAt
            FROM dbo.InterviewInvitations
            WHERE RecruiterId = @UserId OR CreatorId = @UserId
            ORDER BY CreatedAt DESC
            """,
            connection);
        command.Parameters.Add("@UserId", System.Data.SqlDbType.Int).Value = userId;

        var list = new List<InterviewDto>();
        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        while (await reader.ReadAsync(cancellationToken))
        {
            list.Add(new InterviewDto(
                reader.GetInt32(0),
                reader.GetInt32(1),
                reader.GetInt32(2),
                reader.IsDBNull(3) ? null : reader.GetInt32(3),
                reader.IsDBNull(4) ? (DateTime?)null : reader.GetDateTime(4),
                reader.IsDBNull(5) ? null : reader.GetString(5),
                reader.IsDBNull(6) ? null : reader.GetString(6),
                reader.IsDBNull(7) ? null : reader.GetString(7),
                reader.GetString(8),
                reader.GetDateTime(9)
            ));
        }
        return Results.Ok(list);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve interviews.", statusCode: 503);
    }
}).WithName("GetUserInterviews");

app.MapPost("/api/interviews", async (
    CreateInterviewRequest request,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (request.RecruiterId <= 0 || request.CreatorId <= 0)
    {
        return Results.BadRequest(new ErrorResponse("RecruiterId and CreatorId are required."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            INSERT INTO dbo.InterviewInvitations (RecruiterId, CreatorId, ProjectId, ScheduledAt, Location, SalaryOffer, Note, Status)
            OUTPUT INSERTED.InvitationId, INSERTED.CreatedAt
            VALUES (@RecruiterId, @CreatorId, @ProjectId, @ScheduledAt, @Location, @SalaryOffer, @Note, 'Pending')
            """,
            connection);
        command.Parameters.Add("@RecruiterId", System.Data.SqlDbType.Int).Value = request.RecruiterId;
        command.Parameters.Add("@CreatorId", System.Data.SqlDbType.Int).Value = request.CreatorId;
        command.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = (object?)request.ProjectId ?? DBNull.Value;
        command.Parameters.Add("@ScheduledAt", System.Data.SqlDbType.DateTime2).Value = (object?)request.ScheduledAt ?? DBNull.Value;
        command.Parameters.Add("@Location", System.Data.SqlDbType.NVarChar, 300).Value = (object?)request.Location?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@SalaryOffer", System.Data.SqlDbType.NVarChar, 100).Value = (object?)request.SalaryOffer?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@Note", System.Data.SqlDbType.NVarChar, 2000).Value = (object?)request.Note?.Trim() ?? DBNull.Value;

        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken)) return Results.Problem("Failed to create interview invitation.", statusCode: 500);

        int invitationId = reader.GetInt32(0);
        DateTime createdAt = reader.GetDateTime(1);

        var dto = new InterviewDto(
            invitationId,
            request.RecruiterId,
            request.CreatorId,
            request.ProjectId,
            request.ScheduledAt,
            request.Location,
            request.SalaryOffer,
            request.Note,
            "Pending",
            createdAt
        );
        return Results.Created($"/api/interviews/{invitationId}", dto);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not create interview invitation.", statusCode: 503);
    }
}).WithName("CreateInterview");

app.MapPut("/api/interviews/{id:int}/status", async (
    int id,
    UpdateInterviewStatusRequest request,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (string.IsNullOrWhiteSpace(request.Status) ||
        request.Status is not ("Pending" or "Accepted" or "Declined" or "Proposed" or "Cancelled"))
    {
        return Results.BadRequest(new ErrorResponse("Valid status is required."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            "UPDATE dbo.InterviewInvitations SET Status = @Status WHERE InvitationId = @InvitationId",
            connection);
        command.Parameters.Add("@Status", System.Data.SqlDbType.VarChar, 20).Value = request.Status.Trim();
        command.Parameters.Add("@InvitationId", System.Data.SqlDbType.Int).Value = id;

        int rows = await command.ExecuteNonQueryAsync(cancellationToken);
        if (rows == 0) return Results.NotFound();

        return Results.Ok(new { message = "Interview status updated successfully." });
    }
    catch (SqlException)
    {
        return Results.Problem("Could not update interview status.", statusCode: 503);
    }
}).WithName("UpdateInterviewStatus");

app.MapGet("/api/projects", async (
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT ProjectId, CreatorId, Title, Tagline, Description, RepositoryUrl, DemoUrl, CoverImageUrl, Location, Latitude, Longitude, LocationPrivacy, Status, CreatedAt
            FROM dbo.Projects
            WHERE Status = 'Published' AND LocationPrivacy <> 'Hidden'
            ORDER BY CreatedAt DESC
            """,
            connection);

        var projects = new List<ProjectDto>();
        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        while (await reader.ReadAsync(cancellationToken))
        {
            projects.Add(new ProjectDto(
                reader.GetInt32(0),
                reader.GetInt32(1),
                reader.GetString(2),
                reader.IsDBNull(3) ? null : reader.GetString(3),
                reader.IsDBNull(4) ? null : reader.GetString(4),
                reader.IsDBNull(5) ? null : reader.GetString(5),
                reader.IsDBNull(6) ? null : reader.GetString(6),
                reader.IsDBNull(7) ? null : reader.GetString(7),
                reader.IsDBNull(8) ? null : reader.GetString(8),
                reader.IsDBNull(9) ? null : reader.GetDecimal(9),
                reader.IsDBNull(10) ? null : reader.GetDecimal(10),
                reader.GetString(11),
                reader.GetString(12),
                reader.GetDateTime(13)
            ));
        }
        return Results.Ok(projects);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve projects.", statusCode: 503);
    }
}).WithName("GetAllPublishedProjects");

app.MapGet("/api/projects/creator/{creatorId:int}", async (
    int creatorId,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT ProjectId, CreatorId, Title, Tagline, Description, RepositoryUrl, DemoUrl, CoverImageUrl, Location, Latitude, Longitude, LocationPrivacy, Status, CreatedAt
            FROM dbo.Projects
            WHERE CreatorId = @CreatorId
            ORDER BY CreatedAt DESC
            """,
            connection);
        command.Parameters.Add("@CreatorId", System.Data.SqlDbType.Int).Value = creatorId;

        var projects = new List<ProjectDto>();
        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        while (await reader.ReadAsync(cancellationToken))
        {
            projects.Add(new ProjectDto(
                reader.GetInt32(0),
                reader.GetInt32(1),
                reader.GetString(2),
                reader.IsDBNull(3) ? null : reader.GetString(3),
                reader.IsDBNull(4) ? null : reader.GetString(4),
                reader.IsDBNull(5) ? null : reader.GetString(5),
                reader.IsDBNull(6) ? null : reader.GetString(6),
                reader.IsDBNull(7) ? null : reader.GetString(7),
                reader.IsDBNull(8) ? null : reader.GetString(8),
                reader.IsDBNull(9) ? null : reader.GetDecimal(9),
                reader.IsDBNull(10) ? null : reader.GetDecimal(10),
                reader.GetString(11),
                reader.GetString(12),
                reader.GetDateTime(13)
            ));
        }
        return Results.Ok(projects);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve projects.", statusCode: 503);
    }
}).WithName("GetCreatorProjects");

app.MapGet("/api/projects/{id:int}", async (
    int id,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT ProjectId, CreatorId, Title, Tagline, Description, RepositoryUrl, DemoUrl, CoverImageUrl, Location, Latitude, Longitude, LocationPrivacy, Status, CreatedAt
            FROM dbo.Projects
            WHERE ProjectId = @ProjectId
            """,
            connection);
        command.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = id;

        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken)) return Results.NotFound();

        var project = new ProjectDto(
            reader.GetInt32(0),
            reader.GetInt32(1),
            reader.GetString(2),
            reader.IsDBNull(3) ? null : reader.GetString(3),
            reader.IsDBNull(4) ? null : reader.GetString(4),
            reader.IsDBNull(5) ? null : reader.GetString(5),
            reader.IsDBNull(6) ? null : reader.GetString(6),
            reader.IsDBNull(7) ? null : reader.GetString(7),
            reader.IsDBNull(8) ? null : reader.GetString(8),
            reader.IsDBNull(9) ? null : reader.GetDecimal(9),
            reader.IsDBNull(10) ? null : reader.GetDecimal(10),
            reader.GetString(11),
            reader.GetString(12),
            reader.GetDateTime(13)
        );
        return Results.Ok(project);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve project.", statusCode: 503);
    }
}).WithName("GetProjectDetail");

app.MapPost("/api/projects", async (
    CreateProjectRequest request,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (string.IsNullOrWhiteSpace(request.Title) || request.CreatorId <= 0)
    {
        return Results.BadRequest(new ErrorResponse("Title and CreatorId are required."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            INSERT INTO dbo.Projects (CreatorId, Title, Tagline, Description, RepositoryUrl, DemoUrl, CoverImageUrl, Location, Latitude, Longitude, LocationPrivacy, Status)
            OUTPUT INSERTED.ProjectId, INSERTED.CreatedAt
            VALUES (@CreatorId, @Title, @Tagline, @Description, @RepositoryUrl, @DemoUrl, @CoverImageUrl, @Location, @Latitude, @Longitude, @LocationPrivacy, @Status)
            """,
            connection);

        command.Parameters.Add("@CreatorId", System.Data.SqlDbType.Int).Value = request.CreatorId;
        command.Parameters.Add("@Title", System.Data.SqlDbType.NVarChar, 200).Value = request.Title.Trim();
        command.Parameters.Add("@Tagline", System.Data.SqlDbType.NVarChar, 128).Value = (object?)request.Tagline?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@Description", System.Data.SqlDbType.NVarChar, -1).Value = (object?)request.Description?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@RepositoryUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)request.RepositoryUrl?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@DemoUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)request.DemoUrl?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@CoverImageUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)request.CoverImageUrl?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@Location", System.Data.SqlDbType.NVarChar, 150).Value = (object?)request.Location?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@Latitude", System.Data.SqlDbType.Decimal).Value = (object?)request.Latitude ?? DBNull.Value;
        command.Parameters.Add("@Longitude", System.Data.SqlDbType.Decimal).Value = (object?)request.Longitude ?? DBNull.Value;
        command.Parameters.Add("@LocationPrivacy", System.Data.SqlDbType.VarChar, 20).Value = request.LocationPrivacy ?? "Area";
        command.Parameters.Add("@Status", System.Data.SqlDbType.VarChar, 20).Value = request.Status ?? "Published";

        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken)) return Results.Problem("Failed to create project.", statusCode: 500);

        int projectId = reader.GetInt32(0);
        DateTime createdAt = reader.GetDateTime(1);

        var created = new ProjectDto(
            projectId,
            request.CreatorId,
            request.Title.Trim(),
            request.Tagline,
            request.Description,
            request.RepositoryUrl,
            request.DemoUrl,
            request.CoverImageUrl,
            request.Location,
            request.Latitude,
            request.Longitude,
            request.LocationPrivacy ?? "Area",
            request.Status ?? "Published",
            createdAt
        );
        return Results.Created($"/api/projects/{projectId}", created);
    }
    catch (SqlException exception) when (exception.Number is 2601 or 2627)
    {
        return Results.Conflict(new ErrorResponse("A project with this title already exists for this creator."));
    }
    catch (SqlException)
    {
        return Results.Problem("Could not create project.", statusCode: 503);
    }
}).WithName("CreateProject");

app.MapPut("/api/projects/{id:int}", async (
    int id,
    UpdateProjectRequest request,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (string.IsNullOrWhiteSpace(request.Title) || request.CreatorId <= 0)
    {
        return Results.BadRequest(new ErrorResponse("Title and CreatorId are required."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);

        await using var checkCmd = new SqlCommand("SELECT CreatorId FROM dbo.Projects WHERE ProjectId = @ProjectId", connection);
        checkCmd.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = id;
        var ownerId = await checkCmd.ExecuteScalarAsync(cancellationToken);
        if (ownerId is not int owner || owner != request.CreatorId)
        {
            return Results.Forbid();
        }

        await using var command = new SqlCommand(
            """
            UPDATE dbo.Projects
            SET Title = @Title,
                Tagline = @Tagline,
                Description = @Description,
                RepositoryUrl = @RepositoryUrl,
                DemoUrl = @DemoUrl,
                CoverImageUrl = @CoverImageUrl,
                Location = @Location,
                Latitude = @Latitude,
                Longitude = @Longitude,
                LocationPrivacy = @LocationPrivacy,
                Status = @Status
            WHERE ProjectId = @ProjectId AND CreatorId = @CreatorId
            """,
            connection);

        command.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = id;
        command.Parameters.Add("@CreatorId", System.Data.SqlDbType.Int).Value = request.CreatorId;
        command.Parameters.Add("@Title", System.Data.SqlDbType.NVarChar, 200).Value = request.Title.Trim();
        command.Parameters.Add("@Tagline", System.Data.SqlDbType.NVarChar, 128).Value = (object?)request.Tagline?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@Description", System.Data.SqlDbType.NVarChar, -1).Value = (object?)request.Description?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@RepositoryUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)request.RepositoryUrl?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@DemoUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)request.DemoUrl?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@CoverImageUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)request.CoverImageUrl?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@Location", System.Data.SqlDbType.NVarChar, 150).Value = (object?)request.Location?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@Latitude", System.Data.SqlDbType.Decimal).Value = (object?)request.Latitude ?? DBNull.Value;
        command.Parameters.Add("@Longitude", System.Data.SqlDbType.Decimal).Value = (object?)request.Longitude ?? DBNull.Value;
        command.Parameters.Add("@LocationPrivacy", System.Data.SqlDbType.VarChar, 20).Value = request.LocationPrivacy ?? "Area";
        command.Parameters.Add("@Status", System.Data.SqlDbType.VarChar, 20).Value = request.Status ?? "Published";

        int rowsAffected = await command.ExecuteNonQueryAsync(cancellationToken);
        if (rowsAffected == 0) return Results.NotFound();

        return Results.Ok(new { message = "Project updated successfully." });
    }
    catch (SqlException)
    {
        return Results.Problem("Could not update project.", statusCode: 503);
    }
}).WithName("UpdateProject");

app.MapDelete("/api/projects/{id:int}", async (
    int id,
    int creatorId,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (creatorId <= 0) return Results.BadRequest(new ErrorResponse("CreatorId is required."));

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);

        await using var checkCmd = new SqlCommand("SELECT CreatorId FROM dbo.Projects WHERE ProjectId = @ProjectId", connection);
        checkCmd.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = id;
        var ownerId = await checkCmd.ExecuteScalarAsync(cancellationToken);
        if (ownerId is not int owner || owner != creatorId)
        {
            return Results.Forbid();
        }

        await using var command = new SqlCommand("DELETE FROM dbo.Projects WHERE ProjectId = @ProjectId AND CreatorId = @CreatorId", connection);
        command.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = id;
        command.Parameters.Add("@CreatorId", System.Data.SqlDbType.Int).Value = creatorId;

        int rowsAffected = await command.ExecuteNonQueryAsync(cancellationToken);
        if (rowsAffected == 0) return Results.NotFound();

        return Results.Ok(new { message = "Project deleted successfully." });
    }
    catch (SqlException)
    {
        return Results.Problem("Could not delete project.", statusCode: 503);
    }
}).WithName("DeleteProject");

app.Run();

internal sealed record LoginRequest(string Email, string Password);
internal sealed record RegisterRequest(
    string? Email,
    string? Password,
    string? FullName,
    string? Role,
    string? GithubUrl,
    string? CompanyName);
internal sealed record ForgotPasswordRequest(string? Email);
internal sealed record ResetPasswordRequest(string? Email, string? Token, string? NewPassword);
internal sealed record ProjectDto(
    int ProjectId,
    int CreatorId,
    string Title,
    string? Tagline,
    string? Description,
    string? RepositoryUrl,
    string? DemoUrl,
    string? CoverImageUrl,
    string? Location,
    decimal? Latitude,
    decimal? Longitude,
    string LocationPrivacy,
    string Status,
    DateTime CreatedAt);
internal sealed record CreateProjectRequest(
    int CreatorId,
    string Title,
    string? Tagline,
    string? Description,
    string? RepositoryUrl,
    string? DemoUrl,
    string? CoverImageUrl,
    string? Location,
    decimal? Latitude,
    decimal? Longitude,
    string? LocationPrivacy,
    string? Status);
internal sealed record UpdateProjectRequest(
    int CreatorId,
    string Title,
    string? Tagline,
    string? Description,
    string? RepositoryUrl,
    string? DemoUrl,
    string? CoverImageUrl,
    string? Location,
    decimal? Latitude,
    decimal? Longitude,
    string? LocationPrivacy,
    string? Status);
internal sealed record MessageDto(long MessageId, int SenderId, int ReceiverId, string Content, bool IsRead, DateTime SentAt);
internal sealed record SendMessageRequest(int SenderId, int ReceiverId, string Content);
internal sealed record InterviewDto(int InvitationId, int RecruiterId, int CreatorId, int? ProjectId, DateTime? ScheduledAt, string? Location, string? SalaryOffer, string? Note, string Status, DateTime CreatedAt);
internal sealed record CreateInterviewRequest(int RecruiterId, int CreatorId, int? ProjectId, DateTime? ScheduledAt, string? Location, string? SalaryOffer, string? Note);
internal sealed record UpdateInterviewStatusRequest(string Status);
internal sealed record LoginResponse(int UserId, string Email, string FullName, string Role);
internal sealed record ErrorResponse(string Message);
internal sealed record DatabaseHealthResponse(string Status, string? Database);

internal static class DemoPasswordHasher
{
    private const int Iterations = 600_000;
    private const int SaltSize = 16;
    private const int HashSize = 32;

    public static string Hash(string password)
    {
        var salt = RandomNumberGenerator.GetBytes(SaltSize);
        var hash = Rfc2898DeriveBytes.Pbkdf2(
            Encoding.UTF8.GetBytes(password),
            salt,
            Iterations,
            HashAlgorithmName.SHA256,
            HashSize);
        return $"pbkdf2_sha256${Iterations}${Convert.ToBase64String(salt)}${Convert.ToBase64String(hash)}";
    }

    public static bool Verify(string password, string encodedHash)
    {
        var parts = encodedHash.Split('$');
        if (parts.Length != 4 ||
            parts[0] != "pbkdf2_sha256" ||
            !int.TryParse(parts[1], out var iterations) ||
            iterations is < 100_000 or > 1_000_000)
        {
            return false;
        }

        try
        {
            var salt = Convert.FromBase64String(parts[2]);
            var expectedHash = Convert.FromBase64String(parts[3]);
            if (salt.Length != SaltSize || expectedHash.Length != HashSize)
            {
                return false;
            }

            var actualHash = Rfc2898DeriveBytes.Pbkdf2(
                Encoding.UTF8.GetBytes(password),
                salt,
                iterations,
                HashAlgorithmName.SHA256,
                HashSize);

            return CryptographicOperations.FixedTimeEquals(actualHash, expectedHash);
        }
        catch (FormatException)
        {
            return false;
        }
    }
}
