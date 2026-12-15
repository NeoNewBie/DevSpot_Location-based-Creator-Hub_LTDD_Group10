using System.ComponentModel.DataAnnotations;
using System.Globalization;
using System.Net;
using System.Net.Mail;
using System.Security.Cryptography;
using System.Text;
using System.Text.Encodings.Web;
using System.Text.Unicode;
using System.Threading.RateLimiting;
using Microsoft.AspNetCore.RateLimiting;
using Microsoft.Data.SqlClient;
using Microsoft.Extensions.FileProviders;

var builder = WebApplication.CreateBuilder(args);
builder.Configuration.AddJsonFile("appsettings.Local.json", optional: true, reloadOnChange: true);
builder.Services.ConfigureHttpJsonOptions(options =>
{
    options.SerializerOptions.Encoder = JavaScriptEncoder.Create(UnicodeRanges.All);
});
builder.Services.AddRateLimiter(options =>
{
    options.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
    options.AddPolicy("login", httpContext =>
        RateLimitPartition.GetFixedWindowLimiter(
            partitionKey: httpContext.Connection.RemoteIpAddress?.ToString() ?? "unknown",
            factory: _ => new FixedWindowRateLimiterOptions
            {
                PermitLimit = 10,
                Window = TimeSpan.FromMinutes(1),
                QueueLimit = 0
            }));
    options.AddPolicy("register", httpContext =>
        RateLimitPartition.GetFixedWindowLimiter(
            partitionKey: httpContext.Connection.RemoteIpAddress?.ToString() ?? "unknown",
            factory: _ => new FixedWindowRateLimiterOptions
            {
                PermitLimit = 5,
                Window = TimeSpan.FromMinutes(1),
                QueueLimit = 0
            }));
    options.AddPolicy("password-reset", httpContext =>
        RateLimitPartition.GetFixedWindowLimiter(
            partitionKey: httpContext.Connection.RemoteIpAddress?.ToString() ?? "unknown",
            factory: _ => new FixedWindowRateLimiterOptions
            {
                PermitLimit = 5,
                Window = TimeSpan.FromMinutes(15),
                QueueLimit = 0
            }));
});

var app = builder.Build();
DevSpotDatabaseBootstrap.Initialize(app.Configuration, app.Environment, app.Logger);
app.UseRateLimiter();

var uploadsRoot = Path.Combine(app.Environment.ContentRootPath, "uploads");
var projectUploadsDir = Path.Combine(uploadsRoot, "projects");
Directory.CreateDirectory(projectUploadsDir);
app.UseStaticFiles(new StaticFileOptions
{
    FileProvider = new PhysicalFileProvider(uploadsRoot),
    RequestPath = "/uploads"
});

app.MapPost("/api/uploads/project-image", async (
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }

    if (!httpContext.Request.HasFormContentType)
    {
        return Results.BadRequest(new ErrorResponse("Multipart form data with an image file is required."));
    }

    var form = await httpContext.Request.ReadFormAsync(cancellationToken);
    var file = form.Files["file"] ?? form.Files.FirstOrDefault();
    if (file is null || file.Length == 0)
    {
        return Results.BadRequest(new ErrorResponse("Vui lòng chọn tệp hình ảnh hợp lệ."));
    }

    const long maxBytes = 10L * 1024L * 1024L;
    if (file.Length > maxBytes)
    {
        return Results.BadRequest(new ErrorResponse("Ảnh vượt quá giới hạn 10MB."));
    }

    var ext = Path.GetExtension(file.FileName)?.ToLowerInvariant();
    if (string.IsNullOrWhiteSpace(ext) || ext is not (".jpg" or ".jpeg" or ".png" or ".webp" or ".gif"))
    {
        ext = file.ContentType?.ToLowerInvariant() switch
        {
            "image/png" => ".png",
            "image/webp" => ".webp",
            "image/gif" => ".gif",
            "image/jpeg" or "image/jpg" => ".jpg",
            _ => string.Empty
        };
    }

    if (string.IsNullOrEmpty(ext))
    {
        return Results.BadRequest(new ErrorResponse("Chỉ hỗ trợ ảnh định dạng PNG, JPG, WEBP hoặc GIF."));
    }

    Directory.CreateDirectory(projectUploadsDir);
    var savedFileName = $"p_{authUser.UserId}_{Guid.NewGuid():N}{ext}";
    var savedFullPath = Path.Combine(projectUploadsDir, savedFileName);

    await using (var stream = File.Create(savedFullPath))
    {
        await file.CopyToAsync(stream, cancellationToken);
    }

    var relativeUrl = $"/uploads/projects/{savedFileName}";
    return Results.Ok(new { url = relativeUrl, fileName = savedFileName });
})
.DisableAntiforgery();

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
            SELECT u.UserId, u.Email, u.FullName, u.Role, CONVERT(VARCHAR(256), u.PasswordHash),
                   c.CompanyName
            FROM dbo.Users AS u
            LEFT JOIN dbo.RecruiterProfiles AS rp ON rp.UserId = u.UserId
            LEFT JOIN dbo.Companies AS c ON c.CompanyId = rp.CompanyId
            WHERE u.Email = @Email AND u.IsActive = 1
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

        var userId = reader.GetInt32(0);
        var email = reader.GetString(1);
        var fullName = reader.GetString(2);
        var role = reader.GetString(3);
        var companyName = reader.IsDBNull(5) ? null : reader.GetString(5);
        var token = DevSpotSessionToken.Issue(userId, email, role, configuration);

        return Results.Ok(new LoginResponse(userId, email, fullName, role, token, companyName));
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
        await using var transaction = (SqlTransaction)await connection.BeginTransactionAsync(cancellationToken);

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
                "SELECT CompanyId FROM dbo.Companies WITH (UPDLOCK, HOLDLOCK) WHERE CompanyName = @CompanyName",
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
        var token = DevSpotSessionToken.Issue(userId, email, role, configuration);
        return Results.Ok(new LoginResponse(
            userId,
            email,
            fullName,
            role,
            token,
            role == "Recruiter" ? companyName : null));
    }
    catch (SqlException exception) when (exception.Number is 2601 or 2627)
    {
        return Results.Conflict(new ErrorResponse(
            "The email already exists. Verify the details and try again."));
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

app.MapPost("/api/auth/forgot-password", async (
    ForgotPasswordRequest request,
    IConfiguration configuration,
    ILogger<Program> logger,
    CancellationToken cancellationToken) =>
{
    var email = request.Email?.Trim().ToLowerInvariant();
    if (string.IsNullOrWhiteSpace(email) ||
        email.Length > 254 ||
        !new EmailAddressAttribute().IsValid(email))
    {
        return Results.BadRequest(new ErrorResponse("A valid email address is required."));
    }

    var smtpHost = configuration["Email:SmtpHost"];
    var fromAddress = configuration["Email:FromAddress"];
    if (string.IsNullOrWhiteSpace(smtpHost) || string.IsNullOrWhiteSpace(fromAddress))
    {
        return Results.Problem(
            title: "Password-reset email is not configured on the server.",
            statusCode: StatusCodes.Status503ServiceUnavailable);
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
        int? userId;
        await using (var connection = new SqlConnection(connectionString))
        {
            await connection.OpenAsync(cancellationToken);
            await using var findUser = new SqlCommand(
                "SELECT UserId FROM dbo.Users WHERE LOWER(Email) = @Email AND IsActive = 1",
                connection);
            findUser.Parameters.Add("@Email", System.Data.SqlDbType.NVarChar, 254).Value = email;
            var result = await findUser.ExecuteScalarAsync(cancellationToken);
            userId = result is int id ? id : null;
        }

        if (userId is null)
        {
            return Results.Ok(new { message = "If the account exists, password-reset instructions have been sent." });
        }

        var token = Convert.ToBase64String(RandomNumberGenerator.GetBytes(32))
            .TrimEnd('=')
            .Replace('+', '-')
            .Replace('/', '_');
        var tokenHash = SHA256.HashData(Encoding.UTF8.GetBytes(token));
        var expiresAt = DateTime.UtcNow.AddMinutes(30);

        await using var tokenConnection = new SqlConnection(connectionString);
        await tokenConnection.OpenAsync(cancellationToken);
        await using var transaction = (SqlTransaction)await tokenConnection.BeginTransactionAsync(cancellationToken);
        await using (var saveToken = new SqlCommand(
            """
            MERGE dbo.UserPasswordResetTokens AS target
            USING (SELECT @UserId AS UserId) AS source
            ON target.UserId = source.UserId
            WHEN MATCHED THEN
                UPDATE SET TokenHash = @TokenHash, ExpiresAt = @ExpiresAt, CreatedAt = SYSUTCDATETIME()
            WHEN NOT MATCHED THEN
                INSERT (UserId, TokenHash, ExpiresAt) VALUES (@UserId, @TokenHash, @ExpiresAt);
            """,
            tokenConnection,
            transaction))
        {
            saveToken.Parameters.Add("@UserId", System.Data.SqlDbType.Int).Value = userId.Value;
            saveToken.Parameters.Add("@TokenHash", System.Data.SqlDbType.Binary, 32).Value = tokenHash;
            saveToken.Parameters.Add("@ExpiresAt", System.Data.SqlDbType.DateTime2).Value = expiresAt;
            await saveToken.ExecuteNonQueryAsync(cancellationToken);
        }

        var port = int.TryParse(configuration["Email:SmtpPort"], out var configuredPort)
            ? configuredPort
            : 587;
        var enableSsl = !bool.TryParse(configuration["Email:EnableSsl"], out var configuredSsl) || configuredSsl;
        using var client = new SmtpClient(smtpHost, port)
        {
            EnableSsl = enableSsl,
            Timeout = 15000
        };
        var smtpUser = configuration["Email:SmtpUser"];
        var smtpPassword = configuration["Email:SmtpPassword"];
        if (!string.IsNullOrWhiteSpace(smtpUser))
        {
            client.Credentials = new NetworkCredential(smtpUser, smtpPassword);
        }

        using var message = new MailMessage
        {
            From = new MailAddress(fromAddress, configuration["Email:FromName"] ?? "DevSpot"),
            Subject = "Đặt lại mật khẩu DevSpot",
            Body = $"Mã đặt lại mật khẩu của bạn là:\n\n{token}\n\nMã hết hạn sau 30 phút. Nếu bạn không yêu cầu, hãy bỏ qua email này.",
            IsBodyHtml = false
        };
        message.To.Add(email);
        await client.SendMailAsync(message);

        await transaction.CommitAsync(cancellationToken);
        return Results.Ok(new { message = "If the account exists, password-reset instructions have been sent." });
    }
    catch (SqlException exception)
    {
        logger.LogError(exception, "Password-reset token persistence failed.");
        return Results.Problem(
            title: "Could not prepare password reset.",
            statusCode: StatusCodes.Status503ServiceUnavailable);
    }
    catch (SmtpException exception)
    {
        logger.LogError(exception, "Password-reset email delivery failed.");
        return Results.Problem(
            title: "Could not send password-reset email. Check the email server settings.",
            statusCode: StatusCodes.Status503ServiceUnavailable);
    }
})
.RequireRateLimiting("password-reset")
.WithName("ForgotPassword");

app.MapPost("/api/auth/reset-password", async (
    ResetPasswordRequest request,
    IConfiguration configuration,
    ILogger<Program> logger,
    CancellationToken cancellationToken) =>
{
    var email = request.Email?.Trim().ToLowerInvariant();
    var token = request.Token?.Trim();
    var newPassword = request.NewPassword;
    if (string.IsNullOrWhiteSpace(email) ||
        !new EmailAddressAttribute().IsValid(email) ||
        string.IsNullOrWhiteSpace(token) ||
        string.IsNullOrEmpty(newPassword) ||
        newPassword.Length is < 8 or > 128)
    {
        return Results.BadRequest(new ErrorResponse("Email, reset code, and a password of 8–128 characters are required."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString))
    {
        return Results.Problem(
            title: "SQL Server connection is not configured.",
            statusCode: StatusCodes.Status503ServiceUnavailable);
    }

    var tokenHash = SHA256.HashData(Encoding.UTF8.GetBytes(token));
    var passwordHash = Encoding.ASCII.GetBytes(DemoPasswordHasher.Hash(newPassword));
    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var transaction = await connection.BeginTransactionAsync(cancellationToken);
        await using var updatePassword = new SqlCommand(
            """
            UPDATE u
            SET PasswordHash = @PasswordHash
            FROM dbo.Users AS u
            INNER JOIN dbo.UserPasswordResetTokens AS t ON t.UserId = u.UserId
            WHERE LOWER(u.Email) = @Email
              AND u.IsActive = 1
              AND t.TokenHash = @TokenHash
              AND t.ExpiresAt > SYSUTCDATETIME()
            """,
            connection,
            (SqlTransaction)transaction);
        updatePassword.Parameters.Add("@PasswordHash", System.Data.SqlDbType.VarBinary, 256).Value = passwordHash;
        updatePassword.Parameters.Add("@Email", System.Data.SqlDbType.NVarChar, 254).Value = email;
        updatePassword.Parameters.Add("@TokenHash", System.Data.SqlDbType.Binary, 32).Value = tokenHash;
        var rowsUpdated = await updatePassword.ExecuteNonQueryAsync(cancellationToken);
        if (rowsUpdated == 0)
        {
            await transaction.RollbackAsync(cancellationToken);
            return Results.BadRequest(new ErrorResponse("The reset code is invalid or expired."));
        }

        await using var deleteToken = new SqlCommand(
            "DELETE FROM dbo.UserPasswordResetTokens WHERE TokenHash = @TokenHash",
            connection,
            (SqlTransaction)transaction);
        deleteToken.Parameters.Add("@TokenHash", System.Data.SqlDbType.Binary, 32).Value = tokenHash;
        await deleteToken.ExecuteNonQueryAsync(cancellationToken);
        await transaction.CommitAsync(cancellationToken);
        return Results.Ok(new { message = "Password updated successfully." });
    }
    catch (SqlException exception)
    {
        logger.LogError(exception, "Password-reset transaction failed.");
        return Results.Problem(
            title: "Could not update the password.",
            statusCode: StatusCodes.Status503ServiceUnavailable);
    }
})
.RequireRateLimiting("password-reset")
.WithName("ResetPassword");

app.MapGet("/api/creators", async (
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString))
    {
        return Results.Problem("Database not configured.", statusCode: 503);
    }

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT u.UserId, u.FullName, cp.Headline, cp.School, cp.Location,
                   CASE WHEN cp.LocationPrivacy = 'Area'
                        THEN CAST(ROUND(cp.Latitude, 2) AS DECIMAL(9,6))
                        ELSE cp.Latitude END AS Latitude,
                   CASE WHEN cp.LocationPrivacy = 'Area'
                        THEN CAST(ROUND(cp.Longitude, 2) AS DECIMAL(9,6))
                        ELSE cp.Longitude END AS Longitude,
                   skills.SkillNames,
                   cp.Bio, cp.Major, cp.GithubUrl, cp.PortfolioUrl
            FROM dbo.Users AS u
            INNER JOIN dbo.CreatorProfiles AS cp ON cp.UserId = u.UserId
            OUTER APPLY (
                SELECT STRING_AGG(s.SkillName, N', ') AS SkillNames
                FROM dbo.CreatorSkills AS cs
                INNER JOIN dbo.Skills AS s ON s.SkillId = cs.SkillId
                WHERE cs.CreatorId = u.UserId
            ) AS skills
            WHERE u.IsActive = 1
              AND u.Role = 'Creator'
              AND cp.LocationPrivacy <> 'Hidden'
              AND cp.Latitude IS NOT NULL
              AND cp.Longitude IS NOT NULL
            ORDER BY u.FullName
            """,
            connection);
        var creators = new List<CreatorDto>();
        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        while (await reader.ReadAsync(cancellationToken))
        {
            creators.Add(new CreatorDto(
                reader.GetInt32(0),
                reader.GetString(1),
                reader.IsDBNull(2) ? null : reader.GetString(2),
                reader.IsDBNull(3) ? null : reader.GetString(3),
                reader.IsDBNull(4) ? null : reader.GetString(4),
                reader.IsDBNull(5) ? null : reader.GetDecimal(5),
                reader.IsDBNull(6) ? null : reader.GetDecimal(6),
                reader.IsDBNull(7) ? null : reader.GetString(7),
                reader.IsDBNull(8) ? null : reader.GetString(8),
                reader.IsDBNull(9) ? null : reader.GetString(9),
                reader.IsDBNull(10) ? null : reader.GetString(10),
                reader.IsDBNull(11) ? null : reader.GetString(11)));
        }

        return Results.Ok(creators);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve creators.", statusCode: 503);
    }
}).WithName("GetMapCreators");

app.MapGet("/api/creators/{userId:int}", async (
    int userId,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString))
    {
        return Results.Problem("Database not configured.", statusCode: 503);
    }

    var caller = DevSpotSessionToken.TryValidate(httpContext, configuration);
    var isSelf = caller?.UserId == userId;

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT u.UserId, u.FullName, cp.Headline, cp.School,
                   CASE WHEN @IsSelf = 0 AND cp.LocationPrivacy = 'Hidden' THEN NULL
                        ELSE cp.Location END AS Location,
                   CASE WHEN @IsSelf = 0 AND cp.LocationPrivacy = 'Hidden' THEN NULL
                        WHEN @IsSelf = 0 AND cp.LocationPrivacy = 'Area' THEN CAST(ROUND(cp.Latitude, 2) AS DECIMAL(9,6))
                        ELSE cp.Latitude END AS Latitude,
                   CASE WHEN @IsSelf = 0 AND cp.LocationPrivacy = 'Hidden' THEN NULL
                        WHEN @IsSelf = 0 AND cp.LocationPrivacy = 'Area' THEN CAST(ROUND(cp.Longitude, 2) AS DECIMAL(9,6))
                        ELSE cp.Longitude END AS Longitude,
                   skills.SkillNames,
                   cp.Bio, cp.Major, cp.GithubUrl, cp.PortfolioUrl
            FROM dbo.Users AS u
            INNER JOIN dbo.CreatorProfiles AS cp ON cp.UserId = u.UserId
            OUTER APPLY (
                SELECT STRING_AGG(s.SkillName, N', ') AS SkillNames
                FROM dbo.CreatorSkills AS cs
                INNER JOIN dbo.Skills AS s ON s.SkillId = cs.SkillId
                WHERE cs.CreatorId = u.UserId
            ) AS skills
            WHERE u.UserId = @UserId
              AND u.Role = 'Creator'
              AND u.IsActive = 1
            """,
            connection);
        command.Parameters.Add("@UserId", System.Data.SqlDbType.Int).Value = userId;
        command.Parameters.Add("@IsSelf", System.Data.SqlDbType.Bit).Value = isSelf;
        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken))
        {
            return Results.NotFound(new ErrorResponse("Creator not found."));
        }

        var creator = new CreatorDto(
            reader.GetInt32(0),
            reader.GetString(1),
            reader.IsDBNull(2) ? null : reader.GetString(2),
            reader.IsDBNull(3) ? null : reader.GetString(3),
            reader.IsDBNull(4) ? null : reader.GetString(4),
            reader.IsDBNull(5) ? null : reader.GetDecimal(5),
            reader.IsDBNull(6) ? null : reader.GetDecimal(6),
            reader.IsDBNull(7) ? null : reader.GetString(7),
            reader.IsDBNull(8) ? null : reader.GetString(8),
            reader.IsDBNull(9) ? null : reader.GetString(9),
            reader.IsDBNull(10) ? null : reader.GetString(10),
            reader.IsDBNull(11) ? null : reader.GetString(11));

        return Results.Ok(creator);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve creator profile.", statusCode: 503);
    }
}).WithName("GetCreatorById");

app.MapGet("/api/messages/{userId:int}", async (
    int userId,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }
    if (authUser.UserId != userId)
    {
        return Results.StatusCode(StatusCodes.Status403Forbidden);
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT m.MessageId, m.SenderId, m.ReceiverId, m.Content, m.IsRead, m.SentAt,
                   sender.FullName, receiver.FullName
            FROM dbo.Messages AS m
            INNER JOIN dbo.Users AS sender ON sender.UserId = m.SenderId
            INNER JOIN dbo.Users AS receiver ON receiver.UserId = m.ReceiverId
            WHERE m.SenderId = @UserId OR m.ReceiverId = @UserId
            ORDER BY m.SentAt DESC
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
                reader.GetDateTime(5),
                reader.GetString(6),
                reader.GetString(7)
            ));
        }
        return Results.Ok(messages);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve messages.", statusCode: 503);
    }
}).WithName("GetUserMessages");

app.MapPost("/api/messages/{userId:int}/read", async (
    int userId,
    int senderId,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }
    if (authUser.UserId != userId)
    {
        return Results.StatusCode(StatusCodes.Status403Forbidden);
    }
    if (userId <= 0 || senderId <= 0)
    {
        return Results.BadRequest(new ErrorResponse("Valid user and sender IDs are required."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString))
    {
        return Results.Problem("Database not configured.", statusCode: 503);
    }

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            "UPDATE dbo.Messages SET IsRead = 1 WHERE ReceiverId = @UserId AND SenderId = @SenderId AND IsRead = 0",
            connection);
        command.Parameters.Add("@UserId", System.Data.SqlDbType.Int).Value = userId;
        command.Parameters.Add("@SenderId", System.Data.SqlDbType.Int).Value = senderId;
        await command.ExecuteNonQueryAsync(cancellationToken);
        return Results.Ok(new { message = "Messages marked as read." });
    }
    catch (SqlException)
    {
        return Results.Problem("Could not update message read status.", statusCode: 503);
    }
}).WithName("MarkMessagesRead");

app.MapPost("/api/messages", async (
    SendMessageRequest request,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }

    var trimmedContent = request.Content?.Trim();
    if (request.SenderId <= 0 || request.ReceiverId <= 0 || string.IsNullOrWhiteSpace(trimmedContent))
    {
        return Results.BadRequest(new ErrorResponse("SenderId, ReceiverId, and Content are required."));
    }
    if (authUser.UserId != request.SenderId)
    {
        return Results.StatusCode(StatusCodes.Status403Forbidden);
    }
    if (request.SenderId == request.ReceiverId)
    {
        return Results.BadRequest(new ErrorResponse("Cannot send a message to yourself."));
    }
    if (trimmedContent.Length > 2000)
    {
        return Results.BadRequest(new ErrorResponse("Message content must not exceed 2000 characters."));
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
        command.Parameters.Add("@Content", System.Data.SqlDbType.NVarChar, 2000).Value = trimmedContent;

        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken)) return Results.Problem("Failed to send message.", statusCode: 500);

        long messageId = reader.GetInt64(0);
        DateTime sentAt = reader.GetDateTime(1);

        var msg = new MessageDto(messageId, request.SenderId, request.ReceiverId, trimmedContent, false, sentAt);
        return Results.Created($"/api/messages/{request.SenderId}", msg);
    }
    catch (SqlException ex) when (ex.Number == 547)
    {
        return Results.BadRequest(new ErrorResponse("Invalid sender or receiver account."));
    }
    catch (SqlException)
    {
        return Results.Problem("Could not send message.", statusCode: 503);
    }
}).WithName("SendMessage");

app.MapGet("/api/interviews/user/{userId:int}", async (
    int userId,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }
    if (authUser.UserId != userId)
    {
        return Results.StatusCode(StatusCodes.Status403Forbidden);
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT invitation.InvitationId, invitation.RecruiterId, invitation.CreatorId,
                   invitation.ProjectId, invitation.ScheduledAt, invitation.Location,
                   invitation.SalaryOffer, invitation.Note, invitation.Status, invitation.CreatedAt,
                   COALESCE(company.CompanyName, recruiter.FullName) AS RecruiterName,
                   creator.FullName AS CreatorName,
                   project.Title AS ProjectTitle
            FROM dbo.InterviewInvitations AS invitation
            INNER JOIN dbo.Users AS recruiter ON recruiter.UserId = invitation.RecruiterId
            LEFT JOIN dbo.RecruiterProfiles AS recruiterProfile ON recruiterProfile.UserId = recruiter.UserId
            LEFT JOIN dbo.Companies AS company ON company.CompanyId = recruiterProfile.CompanyId
            INNER JOIN dbo.Users AS creator ON creator.UserId = invitation.CreatorId
            LEFT JOIN dbo.Projects AS project
                ON project.ProjectId = invitation.ProjectId
               AND project.CreatorId = invitation.CreatorId
            WHERE invitation.RecruiterId = @UserId OR invitation.CreatorId = @UserId
            ORDER BY invitation.CreatedAt DESC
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
                reader.GetDateTime(9),
                reader.IsDBNull(10) ? null : reader.GetString(10),
                reader.GetString(11),
                reader.IsDBNull(12) ? null : reader.GetString(12)
            ));
        }
        return Results.Ok(list);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve interviews.", statusCode: 503);
    }
}).WithName("GetUserInterviews");

app.MapGet("/api/interviews/{id:int}", async (
    int id,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT invitation.InvitationId, invitation.RecruiterId, invitation.CreatorId,
                   invitation.ProjectId, invitation.ScheduledAt, invitation.Location,
                   invitation.SalaryOffer, invitation.Note, invitation.Status, invitation.CreatedAt,
                   COALESCE(company.CompanyName, recruiter.FullName) AS RecruiterName,
                   creator.FullName AS CreatorName,
                   project.Title AS ProjectTitle
            FROM dbo.InterviewInvitations AS invitation
            INNER JOIN dbo.Users AS recruiter ON recruiter.UserId = invitation.RecruiterId
            LEFT JOIN dbo.RecruiterProfiles AS recruiterProfile ON recruiterProfile.UserId = recruiter.UserId
            LEFT JOIN dbo.Companies AS company ON company.CompanyId = recruiterProfile.CompanyId
            INNER JOIN dbo.Users AS creator ON creator.UserId = invitation.CreatorId
            LEFT JOIN dbo.Projects AS project
                ON project.ProjectId = invitation.ProjectId
               AND project.CreatorId = invitation.CreatorId
            WHERE invitation.InvitationId = @InvitationId
            """,
            connection);
        command.Parameters.Add("@InvitationId", System.Data.SqlDbType.Int).Value = id;

        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken))
        {
            return Results.NotFound(new ErrorResponse("Interview invitation not found."));
        }

        var recruiterId = reader.GetInt32(1);
        var creatorId = reader.GetInt32(2);
        if (authUser.UserId != recruiterId && authUser.UserId != creatorId)
        {
            return Results.StatusCode(StatusCodes.Status403Forbidden);
        }

        var dto = new InterviewDto(
            reader.GetInt32(0),
            recruiterId,
            creatorId,
            reader.IsDBNull(3) ? null : reader.GetInt32(3),
            reader.IsDBNull(4) ? (DateTime?)null : reader.GetDateTime(4),
            reader.IsDBNull(5) ? null : reader.GetString(5),
            reader.IsDBNull(6) ? null : reader.GetString(6),
            reader.IsDBNull(7) ? null : reader.GetString(7),
            reader.GetString(8),
            reader.GetDateTime(9),
            reader.IsDBNull(10) ? null : reader.GetString(10),
            reader.GetString(11),
            reader.IsDBNull(12) ? null : reader.GetString(12)
        );
        return Results.Ok(dto);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve interview invitation.", statusCode: 503);
    }
}).WithName("GetInterviewById");

app.MapPost("/api/interviews", async (
    CreateInterviewRequest request,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }
    if (request.RecruiterId <= 0 || request.CreatorId <= 0)
    {
        return Results.BadRequest(new ErrorResponse("RecruiterId and CreatorId are required."));
    }
    if (authUser.UserId != request.RecruiterId || !string.Equals(authUser.Role, "Recruiter", StringComparison.Ordinal))
    {
        return Results.StatusCode(StatusCodes.Status403Forbidden);
    }

    DateTime? parsedScheduledAt = null;
    if (!string.IsNullOrWhiteSpace(request.ScheduledAt))
    {
        if (!ApiHelpers.TryParseFlexibleDateTime(request.ScheduledAt, out var dt))
        {
            return Results.BadRequest(new ErrorResponse("ScheduledAt must be a valid ISO-8601 date/time string."));
        }
        parsedScheduledAt = dt;
    }

    var location = request.Location?.Trim();
    var salaryOffer = request.SalaryOffer?.Trim();
    var note = request.Note?.Trim();
    if (location?.Length > 300 || salaryOffer?.Length > 100 || note?.Length > 2000)
    {
        return Results.BadRequest(new ErrorResponse("Location, SalaryOffer, or Note exceeds the maximum length."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);

        await using (var profileCheck = new SqlCommand(
            """
            SELECT
                CASE WHEN EXISTS (SELECT 1 FROM dbo.RecruiterProfiles WHERE UserId = @RecruiterId) THEN 1 ELSE 0 END,
                CASE WHEN EXISTS (SELECT 1 FROM dbo.CreatorProfiles WHERE UserId = @CreatorId) THEN 1 ELSE 0 END
            """,
            connection))
        {
            profileCheck.Parameters.Add("@RecruiterId", System.Data.SqlDbType.Int).Value = request.RecruiterId;
            profileCheck.Parameters.Add("@CreatorId", System.Data.SqlDbType.Int).Value = request.CreatorId;
            await using var checkReader = await profileCheck.ExecuteReaderAsync(cancellationToken);
            if (!await checkReader.ReadAsync(cancellationToken) ||
                checkReader.GetInt32(0) == 0 ||
                checkReader.GetInt32(1) == 0)
            {
                return Results.BadRequest(new ErrorResponse("RecruiterId or CreatorId does not match an active profile."));
            }
        }

        if (request.ProjectId is int projectId)
        {
            await using var projectOwnerCommand = new SqlCommand(
                "SELECT CreatorId FROM dbo.Projects WHERE ProjectId = @ProjectId",
                connection);
            projectOwnerCommand.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = projectId;
            var projectOwner = await projectOwnerCommand.ExecuteScalarAsync(cancellationToken);
            if (projectOwner is not int creatorId)
            {
                return Results.BadRequest(new ErrorResponse("ProjectId does not identify a project."));
            }
            if (creatorId != request.CreatorId)
            {
                return Results.BadRequest(new ErrorResponse("CreatorId must be the author of the selected project."));
            }
        }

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
        command.Parameters.Add("@ScheduledAt", System.Data.SqlDbType.DateTime2).Value = (object?)parsedScheduledAt ?? DBNull.Value;
        command.Parameters.Add("@Location", System.Data.SqlDbType.NVarChar, 300).Value = (object?)location ?? DBNull.Value;
        command.Parameters.Add("@SalaryOffer", System.Data.SqlDbType.NVarChar, 100).Value = (object?)salaryOffer ?? DBNull.Value;
        command.Parameters.Add("@Note", System.Data.SqlDbType.NVarChar, 2000).Value = (object?)note ?? DBNull.Value;

        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken)) return Results.Problem("Failed to create interview invitation.", statusCode: 500);

        int invitationId = reader.GetInt32(0);
        DateTime createdAt = reader.GetDateTime(1);

        var dto = new InterviewDto(
            invitationId,
            request.RecruiterId,
            request.CreatorId,
            request.ProjectId,
            parsedScheduledAt,
            location,
            salaryOffer,
            note,
            "Pending",
            createdAt
        );
        return Results.Created($"/api/interviews/{invitationId}", dto);
    }
    catch (SqlException ex) when (ex.Number == 547)
    {
        return Results.BadRequest(new ErrorResponse("Invalid interview invitation references."));
    }
    catch (SqlException)
    {
        return Results.Problem("Could not create interview invitation.", statusCode: 503);
    }
}).WithName("CreateInterview");

app.MapPut("/api/interviews/{id:int}/status", async (
    int id,
    UpdateInterviewStatusRequest request,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }

    var targetStatus = request.Status?.Trim();
    if (string.IsNullOrWhiteSpace(targetStatus) ||
        targetStatus is not ("Accepted" or "Declined" or "Proposed" or "Cancelled"))
    {
        return Results.BadRequest(new ErrorResponse("Valid target status (Accepted, Declined, Proposed, Cancelled) is required."));
    }

    DateTime? proposedTime = null;
    if (!string.IsNullOrWhiteSpace(request.ProposedScheduledAt))
    {
        if (!ApiHelpers.TryParseFlexibleDateTime(request.ProposedScheduledAt, out var dt))
        {
            return Results.BadRequest(new ErrorResponse("ProposedScheduledAt must be a valid date/time string."));
        }
        proposedTime = dt;
    }

    var noteUpdate = request.Note?.Trim();
    if (noteUpdate?.Length > 2000)
    {
        return Results.BadRequest(new ErrorResponse("Note must not exceed 2000 characters."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);

        int recruiterId;
        int creatorId;
        string currentStatus;
        string? existingNote;
        await using (var selectCmd = new SqlCommand(
            "SELECT RecruiterId, CreatorId, Status, Note FROM dbo.InterviewInvitations WHERE InvitationId = @InvitationId",
            connection))
        {
            selectCmd.Parameters.Add("@InvitationId", System.Data.SqlDbType.Int).Value = id;
            await using var reader = await selectCmd.ExecuteReaderAsync(cancellationToken);
            if (!await reader.ReadAsync(cancellationToken))
            {
                return Results.NotFound(new ErrorResponse("Interview invitation not found."));
            }
            recruiterId = reader.GetInt32(0);
            creatorId = reader.GetInt32(1);
            currentStatus = reader.GetString(2);
            existingNote = reader.IsDBNull(3) ? null : reader.GetString(3);
        }

        if (authUser.UserId != recruiterId && authUser.UserId != creatorId)
        {
            return Results.StatusCode(StatusCodes.Status403Forbidden);
        }

        if (currentStatus is "Declined" or "Cancelled")
        {
            return Results.Conflict(new ErrorResponse($"Cannot change interview status from terminal state '{currentStatus}'."));
        }

        if (targetStatus == "Cancelled")
        {
            if (authUser.UserId != recruiterId)
            {
                return Results.StatusCode(StatusCodes.Status403Forbidden);
            }
        }
        else if (currentStatus == "Accepted")
        {
            return Results.Conflict(new ErrorResponse("Cannot change an already accepted interview except cancelling by the recruiter."));
        }
        else if (targetStatus == "Proposed")
        {
            if (authUser.UserId != creatorId)
            {
                return Results.StatusCode(StatusCodes.Status403Forbidden);
            }
        }
        else if (targetStatus is "Accepted" or "Declined")
        {
            var canRespondToProposal = currentStatus == "Proposed" && (authUser.UserId == recruiterId || authUser.UserId == creatorId);
            var canRespondToPending = currentStatus == "Pending" && authUser.UserId == creatorId;
            if (!canRespondToProposal && !canRespondToPending)
            {
                return Results.StatusCode(StatusCodes.Status403Forbidden);
            }
        }

        var mergedNote = string.IsNullOrWhiteSpace(noteUpdate)
            ? existingNote
            : (string.IsNullOrWhiteSpace(existingNote)
                ? noteUpdate
                : $"{existingNote}\n[Đề xuất mới]: {noteUpdate}");
        if (mergedNote is { Length: > 2000 })
        {
            mergedNote = mergedNote[..2000];
        }

        await using var command = new SqlCommand(
            """
            UPDATE dbo.InterviewInvitations
            SET Status = @Status,
                ScheduledAt = COALESCE(@ProposedScheduledAt, ScheduledAt),
                Note = @Note
            WHERE InvitationId = @InvitationId
            """,
            connection);
        command.Parameters.Add("@Status", System.Data.SqlDbType.VarChar, 20).Value = targetStatus;
        command.Parameters.Add("@ProposedScheduledAt", System.Data.SqlDbType.DateTime2).Value = (object?)proposedTime ?? DBNull.Value;
        command.Parameters.Add("@Note", System.Data.SqlDbType.NVarChar, 2000).Value = (object?)mergedNote ?? DBNull.Value;
        command.Parameters.Add("@InvitationId", System.Data.SqlDbType.Int).Value = id;

        int rows = await command.ExecuteNonQueryAsync(cancellationToken);
        if (rows == 0) return Results.NotFound();

        return Results.Ok(new { message = "Interview status updated successfully.", status = targetStatus });
    }
    catch (SqlException)
    {
        return Results.Problem("Could not update interview status.", statusCode: 503);
    }
}).WithName("UpdateInterviewStatus");

app.MapGet("/api/projects", async (
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    var caller = DevSpotSessionToken.TryValidate(httpContext, configuration);
    var callerId = caller?.UserId ?? -1;

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT p.ProjectId, p.CreatorId, p.Title, p.Tagline, p.Description,
                   p.RepositoryUrl, p.DemoUrl, p.CoverImageUrl, p.Location,
                   CASE WHEN p.CreatorId <> @CallerId AND p.LocationPrivacy = 'Area'
                        THEN CAST(ROUND(p.Latitude, 2) AS DECIMAL(9,6))
                        ELSE p.Latitude END AS Latitude,
                   CASE WHEN p.CreatorId <> @CallerId AND p.LocationPrivacy = 'Area'
                        THEN CAST(ROUND(p.Longitude, 2) AS DECIMAL(9,6))
                        ELSE p.Longitude END AS Longitude,
                   p.LocationPrivacy, p.Status, p.CreatedAt
            FROM dbo.Projects AS p
            INNER JOIN dbo.Users AS u ON u.UserId = p.CreatorId
            WHERE u.IsActive = 1
              AND p.Status = 'Published'
              AND p.LocationPrivacy <> 'Hidden'
            ORDER BY p.CreatedAt DESC
            """,
            connection);
        command.Parameters.Add("@CallerId", System.Data.SqlDbType.Int).Value = callerId;

        var projects = new List<ProjectDto>();
        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        while (await reader.ReadAsync(cancellationToken))
        {
            projects.Add(ApiHelpers.ReadProjectDto(reader));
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
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    var caller = DevSpotSessionToken.TryValidate(httpContext, configuration);
    var isOwner = caller?.UserId == creatorId;

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT p.ProjectId, p.CreatorId, p.Title, p.Tagline, p.Description,
                   p.RepositoryUrl, p.DemoUrl, p.CoverImageUrl,
                   CASE WHEN @IsOwner = 0 AND p.LocationPrivacy = 'Hidden' THEN NULL
                        ELSE p.Location END AS Location,
                   CASE WHEN @IsOwner = 0 AND p.LocationPrivacy = 'Hidden' THEN NULL
                        WHEN @IsOwner = 0 AND p.LocationPrivacy = 'Area' THEN CAST(ROUND(p.Latitude, 2) AS DECIMAL(9,6))
                        ELSE p.Latitude END AS Latitude,
                   CASE WHEN @IsOwner = 0 AND p.LocationPrivacy = 'Hidden' THEN NULL
                        WHEN @IsOwner = 0 AND p.LocationPrivacy = 'Area' THEN CAST(ROUND(p.Longitude, 2) AS DECIMAL(9,6))
                        ELSE p.Longitude END AS Longitude,
                   p.LocationPrivacy, p.Status, p.CreatedAt
            FROM dbo.Projects AS p
            INNER JOIN dbo.Users AS u ON u.UserId = p.CreatorId
            WHERE p.CreatorId = @CreatorId
              AND u.IsActive = 1
              AND (@IsOwner = 1 OR p.Status = 'Published')
            ORDER BY p.CreatedAt DESC
            """,
            connection);
        command.Parameters.Add("@CreatorId", System.Data.SqlDbType.Int).Value = creatorId;
        command.Parameters.Add("@IsOwner", System.Data.SqlDbType.Bit).Value = isOwner;

        var projects = new List<ProjectDto>();
        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        while (await reader.ReadAsync(cancellationToken))
        {
            projects.Add(ApiHelpers.ReadProjectDto(reader));
        }
        return Results.Ok(projects);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve creator projects.", statusCode: 503);
    }
}).WithName("GetCreatorProjects");

app.MapGet("/api/projects/{id:int}", async (
    int id,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    var caller = DevSpotSessionToken.TryValidate(httpContext, configuration);
    var callerId = caller?.UserId ?? -1;

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);
        await using var command = new SqlCommand(
            """
            SELECT p.ProjectId, p.CreatorId, p.Title, p.Tagline, p.Description,
                   p.RepositoryUrl, p.DemoUrl, p.CoverImageUrl,
                   CASE WHEN p.CreatorId <> @CallerId AND p.LocationPrivacy = 'Hidden' THEN NULL
                        ELSE p.Location END AS Location,
                   CASE WHEN p.CreatorId <> @CallerId AND p.LocationPrivacy = 'Hidden' THEN NULL
                        WHEN p.CreatorId <> @CallerId AND p.LocationPrivacy = 'Area' THEN CAST(ROUND(p.Latitude, 2) AS DECIMAL(9,6))
                        ELSE p.Latitude END AS Latitude,
                   CASE WHEN p.CreatorId <> @CallerId AND p.LocationPrivacy = 'Hidden' THEN NULL
                        WHEN p.CreatorId <> @CallerId AND p.LocationPrivacy = 'Area' THEN CAST(ROUND(p.Longitude, 2) AS DECIMAL(9,6))
                        ELSE p.Longitude END AS Longitude,
                   p.LocationPrivacy, p.Status, p.CreatedAt
            FROM dbo.Projects AS p
            INNER JOIN dbo.Users AS u ON u.UserId = p.CreatorId
            WHERE p.ProjectId = @ProjectId
              AND u.IsActive = 1
              AND (p.CreatorId = @CallerId OR p.Status = 'Published')
            """,
            connection);
        command.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = id;
        command.Parameters.Add("@CallerId", System.Data.SqlDbType.Int).Value = callerId;

        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken))
        {
            return Results.NotFound(new ErrorResponse("Project not found."));
        }

        return Results.Ok(ApiHelpers.ReadProjectDto(reader));
    }
    catch (SqlException)
    {
        return Results.Problem("Could not retrieve project.", statusCode: 503);
    }
}).WithName("GetProjectDetail");

app.MapPost("/api/projects", async (
    CreateProjectRequest request,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }
    if (request.CreatorId <= 0 || authUser.UserId != request.CreatorId || !string.Equals(authUser.Role, "Creator", StringComparison.Ordinal))
    {
        return Results.StatusCode(StatusCodes.Status403Forbidden);
    }

    var validationError = ApiHelpers.ValidateProjectFields(
        request.Title,
        request.Tagline,
        request.RepositoryUrl,
        request.DemoUrl,
        request.CoverImageUrl,
        request.Location,
        request.Latitude,
        request.Longitude,
        request.LocationPrivacy,
        request.Status,
        out var normalizedPrivacy,
        out var normalizedStatus);
    if (validationError is not null)
    {
        return Results.BadRequest(new ErrorResponse(validationError));
    }

    var title = request.Title.Trim();
    var tagline = request.Tagline?.Trim();
    var description = request.Description?.Trim();
    var repositoryUrl = request.RepositoryUrl?.Trim();
    var demoUrl = request.DemoUrl?.Trim();
    var coverImageUrl = request.CoverImageUrl?.Trim();
    var location = request.Location?.Trim();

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
        command.Parameters.Add("@Title", System.Data.SqlDbType.NVarChar, 200).Value = title;
        command.Parameters.Add("@Tagline", System.Data.SqlDbType.NVarChar, 128).Value = (object?)tagline ?? DBNull.Value;
        command.Parameters.Add("@Description", System.Data.SqlDbType.NVarChar, -1).Value = (object?)description ?? DBNull.Value;
        command.Parameters.Add("@RepositoryUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)repositoryUrl ?? DBNull.Value;
        command.Parameters.Add("@DemoUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)demoUrl ?? DBNull.Value;
        command.Parameters.Add("@CoverImageUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)coverImageUrl ?? DBNull.Value;
        command.Parameters.Add("@Location", System.Data.SqlDbType.NVarChar, 150).Value = (object?)location ?? DBNull.Value;
        var createLatParam = command.Parameters.Add("@Latitude", System.Data.SqlDbType.Decimal);
        createLatParam.Precision = 9;
        createLatParam.Scale = 6;
        createLatParam.Value = (object?)request.Latitude ?? DBNull.Value;
        var createLonParam = command.Parameters.Add("@Longitude", System.Data.SqlDbType.Decimal);
        createLonParam.Precision = 9;
        createLonParam.Scale = 6;
        createLonParam.Value = (object?)request.Longitude ?? DBNull.Value;
        command.Parameters.Add("@LocationPrivacy", System.Data.SqlDbType.VarChar, 20).Value = normalizedPrivacy;
        command.Parameters.Add("@Status", System.Data.SqlDbType.VarChar, 20).Value = normalizedStatus;

        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken)) return Results.Problem("Failed to create project.", statusCode: 500);

        int projectId = reader.GetInt32(0);
        DateTime createdAt = reader.GetDateTime(1);

        var created = new ProjectDto(
            projectId,
            request.CreatorId,
            title,
            tagline,
            description,
            repositoryUrl,
            demoUrl,
            coverImageUrl,
            location,
            request.Latitude,
            request.Longitude,
            normalizedPrivacy,
            normalizedStatus,
            createdAt
        );
        return Results.Created($"/api/projects/{projectId}", created);
    }
    catch (SqlException exception) when (exception.Number is 2601 or 2627)
    {
        return Results.Conflict(new ErrorResponse("A project with this title already exists for this creator."));
    }
    catch (SqlException exception) when (exception.Number == 547)
    {
        return Results.BadRequest(new ErrorResponse("Creator profile does not exist or project values violate constraints."));
    }
    catch (SqlException)
    {
        return Results.Problem("Could not create project.", statusCode: 503);
    }
}).WithName("CreateProject");

app.MapPut("/api/projects/{id:int}", async (
    int id,
    UpdateProjectRequest request,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }
    if (request.CreatorId <= 0 || authUser.UserId != request.CreatorId)
    {
        return Results.StatusCode(StatusCodes.Status403Forbidden);
    }

    var validationError = ApiHelpers.ValidateProjectFields(
        request.Title,
        request.Tagline,
        request.RepositoryUrl,
        request.DemoUrl,
        request.CoverImageUrl,
        request.Location,
        request.Latitude,
        request.Longitude,
        request.LocationPrivacy,
        request.Status,
        out var normalizedPrivacy,
        out var normalizedStatus);
    if (validationError is not null)
    {
        return Results.BadRequest(new ErrorResponse(validationError));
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
        if (ownerId is null || ownerId == DBNull.Value)
        {
            return Results.NotFound(new ErrorResponse("Project not found."));
        }
        if ((int)ownerId != authUser.UserId)
        {
            return Results.StatusCode(StatusCodes.Status403Forbidden);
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
        command.Parameters.Add("@CreatorId", System.Data.SqlDbType.Int).Value = authUser.UserId;
        command.Parameters.Add("@Title", System.Data.SqlDbType.NVarChar, 200).Value = request.Title.Trim();
        command.Parameters.Add("@Tagline", System.Data.SqlDbType.NVarChar, 128).Value = (object?)request.Tagline?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@Description", System.Data.SqlDbType.NVarChar, -1).Value = (object?)request.Description?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@RepositoryUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)request.RepositoryUrl?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@DemoUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)request.DemoUrl?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@CoverImageUrl", System.Data.SqlDbType.NVarChar, 500).Value = (object?)request.CoverImageUrl?.Trim() ?? DBNull.Value;
        command.Parameters.Add("@Location", System.Data.SqlDbType.NVarChar, 150).Value = (object?)request.Location?.Trim() ?? DBNull.Value;
        var createLatParam = command.Parameters.Add("@Latitude", System.Data.SqlDbType.Decimal);
        createLatParam.Precision = 9;
        createLatParam.Scale = 6;
        createLatParam.Value = (object?)request.Latitude ?? DBNull.Value;
        var createLonParam = command.Parameters.Add("@Longitude", System.Data.SqlDbType.Decimal);
        createLonParam.Precision = 9;
        createLonParam.Scale = 6;
        createLonParam.Value = (object?)request.Longitude ?? DBNull.Value;
        command.Parameters.Add("@LocationPrivacy", System.Data.SqlDbType.VarChar, 20).Value = normalizedPrivacy;
        command.Parameters.Add("@Status", System.Data.SqlDbType.VarChar, 20).Value = normalizedStatus;

        int rowsAffected = await command.ExecuteNonQueryAsync(cancellationToken);
        if (rowsAffected == 0) return Results.NotFound();

        return Results.Ok(new { message = "Project updated successfully." });
    }
    catch (SqlException exception) when (exception.Number is 2601 or 2627)
    {
        return Results.Conflict(new ErrorResponse("A project with this title already exists for this creator."));
    }
    catch (SqlException exception) when (exception.Number == 547)
    {
        return Results.BadRequest(new ErrorResponse("Project values violate database constraints."));
    }
    catch (SqlException)
    {
        return Results.Problem("Could not update project.", statusCode: 503);
    }
}).WithName("UpdateProject");

app.MapDelete("/api/projects/{id:int}", async (
    int id,
    int creatorId,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }
    if (creatorId <= 0) return Results.BadRequest(new ErrorResponse("CreatorId is required."));
    if (authUser.UserId != creatorId)
    {
        return Results.StatusCode(StatusCodes.Status403Forbidden);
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
        if (ownerId is null || ownerId == DBNull.Value)
        {
            return Results.NotFound(new ErrorResponse("Project not found."));
        }
        if ((int)ownerId != authUser.UserId)
        {
            return Results.StatusCode(StatusCodes.Status403Forbidden);
        }

        await using var transaction = (SqlTransaction)await connection.BeginTransactionAsync(cancellationToken);

        await using (var detachInterviews = new SqlCommand(
            "UPDATE dbo.InterviewInvitations SET ProjectId = NULL WHERE ProjectId = @ProjectId",
            connection,
            transaction))
        {
            detachInterviews.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = id;
            await detachInterviews.ExecuteNonQueryAsync(cancellationToken);
        }

        await using (var cleanupNotifications = new SqlCommand(
            "DELETE FROM dbo.Notifications WHERE ReferenceId = @ProjectId AND Type IN ('Project', 'Review', 'Comment')",
            connection,
            transaction))
        {
            cleanupNotifications.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = id;
            await cleanupNotifications.ExecuteNonQueryAsync(cancellationToken);
        }

        int rowsAffected;
        await using (var command = new SqlCommand(
            "DELETE FROM dbo.Projects WHERE ProjectId = @ProjectId AND CreatorId = @CreatorId",
            connection,
            transaction))
        {
            command.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = id;
            command.Parameters.Add("@CreatorId", System.Data.SqlDbType.Int).Value = authUser.UserId;
            rowsAffected = await command.ExecuteNonQueryAsync(cancellationToken);
        }

        if (rowsAffected == 0)
        {
            await transaction.RollbackAsync(cancellationToken);
            return Results.NotFound();
        }

        await transaction.CommitAsync(cancellationToken);
        return Results.Ok(new { message = "Project deleted successfully." });
    }
    catch (SqlException)
    {
        return Results.Problem("Could not delete project.", statusCode: 503);
    }
}).WithName("DeleteProject");

app.MapGet("/api/projects/{projectKey}/comments", async (
    string projectKey,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var normalizedKey = projectKey.Trim();
    if (string.IsNullOrWhiteSpace(normalizedKey)) return Results.BadRequest(new ErrorResponse("ProjectKey is required."));
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    var caller = DevSpotSessionToken.TryValidate(httpContext, configuration);
    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);

        var projectInfo = await ApiHelpers.ResolveProjectInfoAsync(connection, normalizedKey, cancellationToken);
        if (projectInfo is null ||
            (!string.Equals(projectInfo.Status, "Published", StringComparison.OrdinalIgnoreCase) &&
             caller?.UserId != projectInfo.CreatorId))
        {
            return Results.Ok(Array.Empty<ProjectCommentDto>());
        }

        await using var cmd = new SqlCommand(
            """
            SELECT c.CommentId, c.UserId, u.FullName, u.Role, c.Content, c.CreatedAt
            FROM dbo.ProjectComments AS c
            INNER JOIN dbo.Users AS u ON u.UserId = c.UserId
            WHERE c.ProjectId = @ProjectId
            ORDER BY c.CreatedAt DESC, c.CommentId DESC
            """,
            connection);
        cmd.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = projectInfo.ProjectId;

        var list = new List<ProjectCommentDto>();
        await using var reader = await cmd.ExecuteReaderAsync(cancellationToken);
        while (await reader.ReadAsync(cancellationToken))
        {
            list.Add(new ProjectCommentDto(
                reader.GetInt32(0),
                normalizedKey,
                reader.GetInt32(1),
                reader.GetString(2),
                reader.GetString(3),
                reader.GetString(4),
                reader.GetDateTime(5)));
        }
        return Results.Ok(list);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not load project comments.", statusCode: 503);
    }
}).WithName("GetProjectComments");

app.MapPost("/api/projects/{projectKey}/comments", async (
    string projectKey,
    CreateProjectCommentRequest request,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }

    var normalizedKey = projectKey.Trim();
    var content = request.Content?.Trim();
    if (string.IsNullOrWhiteSpace(normalizedKey) || string.IsNullOrWhiteSpace(content))
    {
        return Results.BadRequest(new ErrorResponse("ProjectKey and comment content are required."));
    }
    if (content.Length > 2000)
    {
        return Results.BadRequest(new ErrorResponse("Comment content must not exceed 2000 characters."));
    }

    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);

        var projectInfo = await ApiHelpers.ResolveProjectInfoAsync(connection, normalizedKey, cancellationToken);
        if (projectInfo is null ||
            (!string.Equals(projectInfo.Status, "Published", StringComparison.OrdinalIgnoreCase) &&
             authUser.UserId != projectInfo.CreatorId))
        {
            return Results.NotFound(new ErrorResponse("Project not found for commenting."));
        }
        var projectId = projectInfo.ProjectId;

        string authorName;
        string authorRole;
        await using (var userCmd = new SqlCommand(
            "SELECT FullName, Role FROM dbo.Users WHERE UserId = @UserId AND IsActive = 1",
            connection))
        {
            userCmd.Parameters.Add("@UserId", System.Data.SqlDbType.Int).Value = authUser.UserId;
            await using var userReader = await userCmd.ExecuteReaderAsync(cancellationToken);
            if (!await userReader.ReadAsync(cancellationToken))
            {
                return Results.Unauthorized();
            }
            authorName = userReader.GetString(0);
            authorRole = userReader.GetString(1);
        }

        await using var cmd = new SqlCommand(
            """
            INSERT INTO dbo.ProjectComments (ProjectId, UserId, Content)
            OUTPUT INSERTED.CommentId, INSERTED.CreatedAt
            VALUES (@ProjectId, @UserId, @Content)
            """,
            connection);
        cmd.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = projectId;
        cmd.Parameters.Add("@UserId", System.Data.SqlDbType.Int).Value = authUser.UserId;
        cmd.Parameters.Add("@Content", System.Data.SqlDbType.NVarChar, 2000).Value = content;

        await using var reader = await cmd.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken))
        {
            return Results.Problem("Failed to save project comment.", statusCode: 500);
        }

        var created = new ProjectCommentDto(
            reader.GetInt32(0),
            normalizedKey,
            authUser.UserId,
            authorName,
            authorRole,
            content,
            reader.GetDateTime(1));
        return Results.Ok(created);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not save project comment.", statusCode: 503);
    }
}).WithName("CreateProjectComment");

app.MapGet("/api/projects/{projectKey}/reviews", async (
    string projectKey,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    var normalizedKey = projectKey.Trim();
    if (string.IsNullOrWhiteSpace(normalizedKey)) return Results.BadRequest(new ErrorResponse("ProjectKey is required."));
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    var caller = DevSpotSessionToken.TryValidate(httpContext, configuration);
    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);

        var projectInfo = await ApiHelpers.ResolveProjectInfoAsync(connection, normalizedKey, cancellationToken);
        if (projectInfo is null ||
            (!string.Equals(projectInfo.Status, "Published", StringComparison.OrdinalIgnoreCase) &&
             caller?.UserId != projectInfo.CreatorId))
        {
            return Results.Ok(Array.Empty<ProjectReviewDto>());
        }

        await using var cmd = new SqlCommand(
            """
            SELECT r.ReviewId, r.ReviewerId, u.FullName, u.Role, r.Rating, r.Content, r.CreatedAt
            FROM dbo.ProjectReviews AS r
            INNER JOIN dbo.Users AS u ON u.UserId = r.ReviewerId
            WHERE r.ProjectId = @ProjectId
            ORDER BY r.CreatedAt DESC, r.ReviewId DESC
            """,
            connection);
        cmd.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = projectInfo.ProjectId;

        var list = new List<ProjectReviewDto>();
        await using var reader = await cmd.ExecuteReaderAsync(cancellationToken);
        while (await reader.ReadAsync(cancellationToken))
        {
            list.Add(new ProjectReviewDto(
                reader.GetInt32(0),
                normalizedKey,
                reader.GetInt32(1),
                reader.GetString(2),
                reader.GetString(3),
                Convert.ToDouble(reader.GetByte(4)),
                reader.IsDBNull(5) ? string.Empty : reader.GetString(5),
                reader.GetDateTime(6)));
        }
        return Results.Ok(list);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not load project reviews.", statusCode: 503);
    }
}).WithName("GetProjectReviews");

app.MapPost("/api/projects/{projectKey}/reviews", async (
    string projectKey,
    CreateProjectReviewRequest request,
    HttpContext httpContext,
    IConfiguration configuration,
    CancellationToken cancellationToken) =>
{
    if (DevSpotSessionToken.RequireAuth(httpContext, configuration, out var authUser) is IResult authError)
    {
        return authError;
    }

    var normalizedKey = projectKey.Trim();
    var comment = request.Comment?.Trim();
    if (string.IsNullOrWhiteSpace(normalizedKey) ||
        string.IsNullOrWhiteSpace(comment) ||
        double.IsNaN(request.Rating) ||
        double.IsInfinity(request.Rating) ||
        request.Rating < 1.0 ||
        request.Rating > 5.0)
    {
        return Results.BadRequest(new ErrorResponse("Valid rating (1-5) and review comment are required."));
    }
    if (comment.Length > 2000)
    {
        return Results.BadRequest(new ErrorResponse("Review comment must not exceed 2000 characters."));
    }

    var ratingByte = (byte)Math.Clamp((int)Math.Round(request.Rating, MidpointRounding.AwayFromZero), 1, 5);
    var connectionString = configuration.GetConnectionString("DevSpot");
    if (string.IsNullOrWhiteSpace(connectionString)) return Results.Problem("Database not configured.", statusCode: 503);

    try
    {
        await using var connection = new SqlConnection(connectionString);
        await connection.OpenAsync(cancellationToken);

        var projectInfo = await ApiHelpers.ResolveProjectInfoAsync(connection, normalizedKey, cancellationToken);
        if (projectInfo is null ||
            !string.Equals(projectInfo.Status, "Published", StringComparison.OrdinalIgnoreCase))
        {
            return Results.NotFound(new ErrorResponse("Project not found for review."));
        }
        if (projectInfo.CreatorId == authUser.UserId)
        {
            return Results.BadRequest(new ErrorResponse("Bạn không thể tự đánh giá dự án của chính mình."));
        }
        var projectId = projectInfo.ProjectId;

        string authorName;
        string authorRole;
        await using (var userCmd = new SqlCommand(
            "SELECT FullName, Role FROM dbo.Users WHERE UserId = @UserId AND IsActive = 1",
            connection))
        {
            userCmd.Parameters.Add("@UserId", System.Data.SqlDbType.Int).Value = authUser.UserId;
            await using var userReader = await userCmd.ExecuteReaderAsync(cancellationToken);
            if (!await userReader.ReadAsync(cancellationToken))
            {
                return Results.Unauthorized();
            }
            authorName = userReader.GetString(0);
            authorRole = userReader.GetString(1);
        }

        await using var cmd = new SqlCommand(
            """
            MERGE dbo.ProjectReviews AS target
            USING (SELECT @ProjectId AS ProjectId, @ReviewerId AS ReviewerId) AS source
            ON target.ProjectId = source.ProjectId AND target.ReviewerId = source.ReviewerId
            WHEN MATCHED THEN
                UPDATE SET Rating = @Rating, Content = @Content, CreatedAt = SYSUTCDATETIME()
            WHEN NOT MATCHED THEN
                INSERT (ProjectId, ReviewerId, Rating, Content)
                VALUES (@ProjectId, @ReviewerId, @Rating, @Content)
            OUTPUT inserted.ReviewId, inserted.CreatedAt;
            """,
            connection);
        cmd.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = projectId;
        cmd.Parameters.Add("@ReviewerId", System.Data.SqlDbType.Int).Value = authUser.UserId;
        cmd.Parameters.Add("@Rating", System.Data.SqlDbType.TinyInt).Value = ratingByte;
        cmd.Parameters.Add("@Content", System.Data.SqlDbType.NVarChar, 2000).Value = comment;

        await using var reader = await cmd.ExecuteReaderAsync(cancellationToken);
        if (!await reader.ReadAsync(cancellationToken))
        {
            return Results.Problem("Failed to save project review.", statusCode: 500);
        }

        var created = new ProjectReviewDto(
            reader.GetInt32(0),
            normalizedKey,
            authUser.UserId,
            authorName,
            authorRole,
            ratingByte,
            comment,
            reader.GetDateTime(1));
        return Results.Ok(created);
    }
    catch (SqlException)
    {
        return Results.Problem("Could not save project review.", statusCode: 503);
    }
}).WithName("CreateProjectReview");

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
internal sealed record CreatorDto(
    int UserId,
    string FullName,
    string? Headline,
    string? School,
    string? Location,
    decimal? Latitude,
    decimal? Longitude,
    string? Skills,
    string? Bio = null,
    string? Major = null,
    string? GithubUrl = null,
    string? PortfolioUrl = null);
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
internal sealed record MessageDto(
    long MessageId,
    int SenderId,
    int ReceiverId,
    string Content,
    bool IsRead,
    DateTime SentAt,
    string? SenderName = null,
    string? ReceiverName = null);
internal sealed record SendMessageRequest(int SenderId, int ReceiverId, string Content);
internal sealed record InterviewDto(
    int InvitationId,
    int RecruiterId,
    int CreatorId,
    int? ProjectId,
    DateTime? ScheduledAt,
    string? Location,
    string? SalaryOffer,
    string? Note,
    string Status,
    DateTime CreatedAt,
    string? RecruiterName = null,
    string? CreatorName = null,
    string? ProjectTitle = null);
internal sealed record CreateInterviewRequest(
    int RecruiterId,
    int CreatorId,
    int? ProjectId,
    string? ScheduledAt,
    string? Location,
    string? SalaryOffer,
    string? Note);
internal sealed record UpdateInterviewStatusRequest(
    string Status,
    string? ProposedScheduledAt = null,
    string? Note = null);
internal sealed record ProjectCommentDto(
    int CommentId,
    string ProjectKey,
    int? UserId,
    string AuthorName,
    string AuthorRole,
    string Content,
    DateTime CreatedAt);
internal sealed record CreateProjectCommentRequest(
    int? UserId,
    string? AuthorName,
    string? AuthorRole,
    string? Content);
internal sealed record ProjectReviewDto(
    int ReviewId,
    string ProjectKey,
    int? UserId,
    string AuthorName,
    string AuthorRole,
    double Rating,
    string Comment,
    DateTime CreatedAt);
internal sealed record CreateProjectReviewRequest(
    int? UserId,
    string? AuthorName,
    string? AuthorRole,
    double Rating,
    string? Comment);
internal sealed record LoginResponse(
    int UserId,
    string Email,
    string FullName,
    string Role,
    string? Token = null,
    string? CompanyName = null);
internal sealed record ErrorResponse(string Message);
internal sealed record DatabaseHealthResponse(string Status, string? Database);
internal sealed record AuthenticatedUser(int UserId, string Email, string Role);

internal static class ApiHelpers
{
    public static ProjectDto ReadProjectDto(SqlDataReader reader) => new(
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
        reader.GetDateTime(13));

    public static string? ValidateProjectFields(
        string? title,
        string? tagline,
        string? repositoryUrl,
        string? demoUrl,
        string? coverImageUrl,
        string? location,
        decimal? latitude,
        decimal? longitude,
        string? locationPrivacy,
        string? status,
        out string normalizedPrivacy,
        out string normalizedStatus)
    {
        normalizedPrivacy = string.IsNullOrWhiteSpace(locationPrivacy) ? "Area" : locationPrivacy.Trim();
        normalizedStatus = string.IsNullOrWhiteSpace(status) ? "Published" : status.Trim();

        if (string.IsNullOrWhiteSpace(title) || title.Trim().Length > 200)
        {
            return "Title is required and must not exceed 200 characters.";
        }
        if (tagline?.Trim().Length > 128)
        {
            return "Tagline must not exceed 128 characters.";
        }
        if (repositoryUrl?.Trim().Length > 500 || demoUrl?.Trim().Length > 500 || coverImageUrl?.Trim().Length > 500)
        {
            return "URL fields must not exceed 500 characters.";
        }
        if (location?.Trim().Length > 150)
        {
            return "Location must not exceed 150 characters.";
        }
        if (latitude is < -90m or > 90m)
        {
            return "Latitude must be between -90 and 90.";
        }
        if (longitude is < -180m or > 180m)
        {
            return "Longitude must be between -180 and 180.";
        }
        if (normalizedPrivacy is not ("Exact" or "Area" or "Hidden"))
        {
            return "LocationPrivacy must be Exact, Area, or Hidden.";
        }
        if (normalizedStatus is not ("Draft" or "Published" or "Archived"))
        {
            return "Status must be Draft, Published, or Archived.";
        }

        return null;
    }

    public static bool TryParseFlexibleDateTime(string input, out DateTime result)
    {
        var trimmed = input.Trim();
        string[] formats =
        [
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd'T'HH:mm:ss.fff",
            "yyyy-MM-dd'T'HH:mm:ssK",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "dd/MM/yyyy HH:mm",
            "HH:mm dd/MM/yyyy"
        ];
        if (DateTime.TryParseExact(
                trimmed,
                formats,
                CultureInfo.InvariantCulture,
                DateTimeStyles.AllowWhiteSpaces | DateTimeStyles.AssumeLocal,
                out result))
        {
            return true;
        }
        return DateTime.TryParse(
            trimmed,
            CultureInfo.InvariantCulture,
            DateTimeStyles.AllowWhiteSpaces,
            out result);
    }

    public sealed record ResolvedProjectInfo(int ProjectId, int CreatorId, string Status);

    public static async Task<ResolvedProjectInfo?> ResolveProjectInfoAsync(
        SqlConnection connection,
        string projectKey,
        CancellationToken cancellationToken)
    {
        var trimmed = projectKey.Trim();
        int? lookupId = null;
        if (trimmed.StartsWith("api-", StringComparison.OrdinalIgnoreCase) &&
            int.TryParse(trimmed[4..], NumberStyles.Integer, CultureInfo.InvariantCulture, out var apiId) &&
            apiId > 0)
        {
            lookupId = apiId;
        }
        else if (int.TryParse(trimmed, NumberStyles.Integer, CultureInfo.InvariantCulture, out var numericId) &&
            numericId > 0)
        {
            lookupId = numericId;
        }

        if (lookupId is int id)
        {
            await using var byIdCmd = new SqlCommand(
                "SELECT ProjectId, CreatorId, Status FROM dbo.Projects WHERE ProjectId = @ProjectId",
                connection);
            byIdCmd.Parameters.Add("@ProjectId", System.Data.SqlDbType.Int).Value = id;
            await using var reader = await byIdCmd.ExecuteReaderAsync(cancellationToken);
            if (await reader.ReadAsync(cancellationToken))
            {
                return new ResolvedProjectInfo(reader.GetInt32(0), reader.GetInt32(1), reader.GetString(2));
            }
            return null;
        }

        await using var byTitleCmd = new SqlCommand(
            "SELECT TOP 1 ProjectId, CreatorId, Status FROM dbo.Projects WHERE Title = @Title ORDER BY ProjectId ASC",
            connection);
        byTitleCmd.Parameters.Add("@Title", System.Data.SqlDbType.NVarChar, 200).Value = trimmed;
        await using var titleReader = await byTitleCmd.ExecuteReaderAsync(cancellationToken);
        if (await titleReader.ReadAsync(cancellationToken))
        {
            return new ResolvedProjectInfo(titleReader.GetInt32(0), titleReader.GetInt32(1), titleReader.GetString(2));
        }
        return null;
    }
}

internal static class DevSpotSessionToken
{
    private const string DefaultDevSigningKey = "DevSpot-Local-Dev-Signing-Key-2026-Change-In-Production!";
    private static readonly TimeSpan TokenLifetime = TimeSpan.FromDays(30);

    public static string Issue(int userId, string email, string role, IConfiguration configuration)
    {
        var expiresAtUnix = DateTimeOffset.UtcNow.Add(TokenLifetime).ToUnixTimeSeconds();
        var payloadText = $"{userId}|{role}|{expiresAtUnix}|{email}";
        var payloadBytes = Encoding.UTF8.GetBytes(payloadText);
        var payloadEncoded = Base64UrlEncode(payloadBytes);
        var signature = ComputeSignature(payloadEncoded, configuration);
        return $"{payloadEncoded}.{signature}";
    }

    public static AuthenticatedUser? TryValidate(HttpContext httpContext, IConfiguration configuration)
    {
        if (!httpContext.Request.Headers.TryGetValue("Authorization", out var headerValues))
        {
            return null;
        }

        var header = headerValues.ToString();
        if (!header.StartsWith("Bearer ", StringComparison.OrdinalIgnoreCase))
        {
            return null;
        }

        var token = header["Bearer ".Length..].Trim();
        var dotIndex = token.IndexOf('.');
        if (dotIndex <= 0 || dotIndex == token.Length - 1)
        {
            return null;
        }

        var payloadEncoded = token[..dotIndex];
        var providedSig = token[(dotIndex + 1)..];
        var expectedSig = ComputeSignature(payloadEncoded, configuration);
        var providedBytes = Encoding.ASCII.GetBytes(providedSig);
        var expectedBytes = Encoding.ASCII.GetBytes(expectedSig);
        if (providedBytes.Length != expectedBytes.Length ||
            !CryptographicOperations.FixedTimeEquals(providedBytes, expectedBytes))
        {
            return null;
        }

        try
        {
            var payloadText = Encoding.UTF8.GetString(Base64UrlDecode(payloadEncoded));
            var parts = payloadText.Split('|', 4);
            if (parts.Length != 4 ||
                !int.TryParse(parts[0], NumberStyles.Integer, CultureInfo.InvariantCulture, out var userId) ||
                userId <= 0 ||
                !long.TryParse(parts[2], NumberStyles.Integer, CultureInfo.InvariantCulture, out var expiresAtUnix))
            {
                return null;
            }

            if (DateTimeOffset.UtcNow.ToUnixTimeSeconds() > expiresAtUnix)
            {
                return null;
            }

            var role = parts[1];
            var email = parts[3];
            return new AuthenticatedUser(userId, email, role);
        }
        catch
        {
            return null;
        }
    }

    public static IResult? RequireAuth(HttpContext httpContext, IConfiguration configuration, out AuthenticatedUser user)
    {
        var authenticated = TryValidate(httpContext, configuration);
        if (authenticated is null)
        {
            user = new AuthenticatedUser(0, string.Empty, string.Empty);
            return Results.Unauthorized();
        }
        user = authenticated;
        return null;
    }

    private static string ComputeSignature(string payloadEncoded, IConfiguration configuration)
    {
        var secret = configuration["Auth:SigningKey"];
        if (string.IsNullOrWhiteSpace(secret))
        {
            secret = DefaultDevSigningKey;
        }

        using var hmac = new HMACSHA256(Encoding.UTF8.GetBytes(secret));
        var hash = hmac.ComputeHash(Encoding.ASCII.GetBytes(payloadEncoded));
        return Base64UrlEncode(hash);
    }

    private static string Base64UrlEncode(byte[] bytes) =>
        Convert.ToBase64String(bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_');

    private static byte[] Base64UrlDecode(string input)
    {
        var padded = input.Replace('-', '+').Replace('_', '/');
        switch (padded.Length % 4)
        {
            case 2: padded += "=="; break;
            case 3: padded += "="; break;
        }
        return Convert.FromBase64String(padded);
    }
}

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
