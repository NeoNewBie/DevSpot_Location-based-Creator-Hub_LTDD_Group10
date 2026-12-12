using System.Text.RegularExpressions;
using Microsoft.Data.SqlClient;

internal static class DevSpotDatabaseBootstrap
{
    private const string DefaultDatabaseName = "DevSpotCreatorHub";

    private static readonly string[] FallbackServers =
    [
        "localhost",
        @".\SQLEXPRESS",
        @".\MSSQLSERVER01",
        @"(localdb)\MSSQLLocalDB"
    ];

    public static void Initialize(IConfiguration configuration, IHostEnvironment environment, ILogger logger)
    {
        var configured = configuration.GetConnectionString("DevSpot");
        var candidates = BuildCandidates(configured, environment.IsDevelopment());

        foreach (var candidate in candidates)
        {
            if (TryResolveAndEnsureDatabase(candidate, environment.ContentRootPath, logger, out var resolvedConnectionString))
            {
                configuration["ConnectionStrings:DevSpot"] = resolvedConnectionString;
                var info = new SqlConnectionStringBuilder(resolvedConnectionString);
                logger.LogInformation(
                    "[DevSpot] Using SQL Server '{DataSource}', database '{Database}'.",
                    info.DataSource,
                    info.InitialCatalog);
                return;
            }
        }

        logger.LogWarning(
            "[DevSpot] Could not connect to any local SQL Server instance. " +
            "Ensure SQL Server is running or set ConnectionStrings:DevSpot in backend/DevSpot.Api/appsettings.Local.json.");
    }

    private static List<string> BuildCandidates(string? configured, bool includeFallbacks)
    {
        var candidates = new List<string>();
        var seenServers = new HashSet<string>(StringComparer.OrdinalIgnoreCase);

        if (!string.IsNullOrWhiteSpace(configured))
        {
            candidates.Add(configured);
            try
            {
                var builder = new SqlConnectionStringBuilder(configured);
                if (!string.IsNullOrWhiteSpace(builder.DataSource))
                {
                    seenServers.Add(builder.DataSource.Trim());
                }
            }
            catch
            {
                // Ignore malformed connection string when recording seen servers.
            }
        }

        if (includeFallbacks)
        {
            foreach (var server in FallbackServers)
            {
                if (!seenServers.Add(server))
                {
                    continue;
                }

                var builder = new SqlConnectionStringBuilder
                {
                    DataSource = server,
                    InitialCatalog = DefaultDatabaseName,
                    IntegratedSecurity = true,
                    Encrypt = true,
                    TrustServerCertificate = true
                };
                candidates.Add(builder.ConnectionString);
            }
        }

        return candidates;
    }

    private static bool TryResolveAndEnsureDatabase(
        string connectionString,
        string contentRootPath,
        ILogger logger,
        out string resolvedConnectionString)
    {
        resolvedConnectionString = connectionString;

        SqlConnectionStringBuilder targetBuilder;
        try
        {
            targetBuilder = new SqlConnectionStringBuilder(connectionString);
        }
        catch
        {
            return false;
        }

        if (string.IsNullOrWhiteSpace(targetBuilder.InitialCatalog))
        {
            targetBuilder.InitialCatalog = DefaultDatabaseName;
        }

        var probeTarget = new SqlConnectionStringBuilder(targetBuilder.ConnectionString)
        {
            ConnectTimeout = 3
        };

        try
        {
            using var connection = new SqlConnection(probeTarget.ConnectionString);
            connection.Open();

            if (!HasUsersTable(connection))
            {
                RunSchemaScriptIfFound(connection, contentRootPath, logger);
            }

            resolvedConnectionString = targetBuilder.ConnectionString;
            return true;
        }
        catch (SqlException)
        {
            // Database may not exist yet on this SQL Server instance; try connecting to master.
        }

        var masterBuilder = new SqlConnectionStringBuilder(targetBuilder.ConnectionString)
        {
            InitialCatalog = "master",
            ConnectTimeout = 3
        };

        try
        {
            using var masterConnection = new SqlConnection(masterBuilder.ConnectionString);
            masterConnection.Open();

            logger.LogInformation(
                "[DevSpot] SQL Server '{DataSource}' is reachable. Initializing database '{Database}'...",
                masterBuilder.DataSource,
                targetBuilder.InitialCatalog);

            if (RunSchemaScriptIfFound(masterConnection, contentRootPath, logger))
            {
                resolvedConnectionString = targetBuilder.ConnectionString;
                return true;
            }
        }
        catch (SqlException)
        {
            return false;
        }

        return false;
    }

    private static bool HasUsersTable(SqlConnection connection)
    {
        using var command = new SqlCommand("SELECT OBJECT_ID(N'dbo.Users', N'U')", connection);
        var result = command.ExecuteScalar();
        return result is not null && result != DBNull.Value;
    }

    private static bool RunSchemaScriptIfFound(SqlConnection connection, string contentRootPath, ILogger logger)
    {
        var scriptPath = FindSchemaScript(contentRootPath);
        if (scriptPath is null)
        {
            logger.LogWarning("[DevSpot] Could not find database/DevSpot_CreatorHub.sql to initialize the database.");
            return false;
        }

        var sql = File.ReadAllText(scriptPath);
        var batches = Regex.Split(sql, @"^\s*GO\s*$", RegexOptions.Multiline | RegexOptions.IgnoreCase);

        foreach (var rawBatch in batches)
        {
            var batch = rawBatch.Trim();
            if (string.IsNullOrWhiteSpace(batch))
            {
                continue;
            }

            using var command = new SqlCommand(batch, connection)
            {
                CommandTimeout = 60
            };
            command.ExecuteNonQuery();
        }

        logger.LogInformation("[DevSpot] Database schema and seed data initialized from '{ScriptPath}'.", scriptPath);
        return true;
    }

    private static string? FindSchemaScript(string contentRootPath)
    {
        var roots = new[] { contentRootPath, AppContext.BaseDirectory };
        foreach (var start in roots)
        {
            var dir = new DirectoryInfo(start);
            for (var depth = 0; depth < 6 && dir is not null; depth++)
            {
                var candidate = Path.Combine(dir.FullName, "database", "DevSpot_CreatorHub.sql");
                if (File.Exists(candidate))
                {
                    return candidate;
                }
                dir = dir.Parent;
            }
        }

        return null;
    }
}
