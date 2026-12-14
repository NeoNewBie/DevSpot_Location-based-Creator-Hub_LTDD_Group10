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

    private static readonly string[] RequiredTables =
    [
        "dbo.Users",
        "dbo.UserPasswordResetTokens",
        "dbo.CreatorProfiles",
        "dbo.Companies",
        "dbo.RecruiterProfiles",
        "dbo.Projects",
        "dbo.Messages",
        "dbo.InterviewInvitations",
        "dbo.ProjectComments",
        "dbo.ProjectReviews"
    ];

    public static void Initialize(IConfiguration configuration, IHostEnvironment environment, ILogger logger)
    {
        var configured = configuration.GetConnectionString("DevSpot");
        var candidates = BuildCandidates(configured, environment.IsDevelopment());

        if (candidates.Count == 0)
        {
            logger.LogWarning(
                "[DevSpot] No SQL Server connection string configured. " +
                "Set ConnectionStrings:DevSpot in backend/DevSpot.Api/appsettings.Local.json.");
            return;
        }

        // Always try explicitly configured candidate first so a faster fallback instance never overrides it.
        var startIndex = 0;
        if (!string.IsNullOrWhiteSpace(configured))
        {
            var configuredProbe = ProbeCandidate(candidates[0], CancellationToken.None);
            if (configuredProbe is not null &&
                EnsureDatabaseReady(configuredProbe, environment.ContentRootPath, logger, out var configuredResolved))
            {
                ApplyResolvedConnection(configuration, configuredResolved, logger);
                return;
            }
            startIndex = 1;
        }

        var remaining = candidates.Skip(startIndex).ToList();
        foreach (var probeResult in ProbeCandidatesInPriorityOrder(remaining))
        {
            if (EnsureDatabaseReady(probeResult, environment.ContentRootPath, logger, out var resolvedConnectionString))
            {
                ApplyResolvedConnection(configuration, resolvedConnectionString, logger);
                return;
            }
        }

        logger.LogWarning(
            "[DevSpot] Could not connect to or initialize any local SQL Server instance. " +
            "Ensure SQL Server is running or set ConnectionStrings:DevSpot in backend/DevSpot.Api/appsettings.Local.json.");
    }

    private static void ApplyResolvedConnection(
        IConfiguration configuration,
        string resolvedConnectionString,
        ILogger logger)
    {
        configuration["ConnectionStrings:DevSpot"] = resolvedConnectionString;
        var info = new SqlConnectionStringBuilder(resolvedConnectionString);
        logger.LogInformation(
            "[DevSpot] Using SQL Server '{DataSource}', database '{Database}'.",
            info.DataSource,
            info.InitialCatalog);
    }

    private sealed record ProbeResult(string TargetConnectionString, bool DatabaseExists);

    private static IEnumerable<ProbeResult> ProbeCandidatesInPriorityOrder(List<string> candidates)
    {
        if (candidates.Count == 0)
        {
            yield break;
        }

        var tasks = candidates
            .Select(candidate => Task.Run(() => ProbeCandidate(candidate, CancellationToken.None)))
            .ToList();

        foreach (var task in tasks)
        {
            ProbeResult? result = null;
            try
            {
                result = task.GetAwaiter().GetResult();
            }
            catch
            {
                // Ignore failed fallback probes.
            }

            if (result is not null)
            {
                yield return result;
            }
        }
    }

    private static ProbeResult? ProbeCandidate(string connectionString, CancellationToken cancellationToken)
    {
        SqlConnectionStringBuilder targetBuilder;
        try
        {
            targetBuilder = new SqlConnectionStringBuilder(connectionString);
        }
        catch
        {
            return null;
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
            connection.OpenAsync(cancellationToken).GetAwaiter().GetResult();
            return new ProbeResult(targetBuilder.ConnectionString, DatabaseExists: true);
        }
        catch (SqlException ex) when (ex.Number == 4060)
        {
            // Server is reachable, but the target database does not exist yet; verify master.
        }
        catch
        {
            return null;
        }

        var masterBuilder = new SqlConnectionStringBuilder(targetBuilder.ConnectionString)
        {
            InitialCatalog = "master",
            ConnectTimeout = 3
        };

        try
        {
            using var masterConnection = new SqlConnection(masterBuilder.ConnectionString);
            masterConnection.OpenAsync(cancellationToken).GetAwaiter().GetResult();
            return new ProbeResult(targetBuilder.ConnectionString, DatabaseExists: false);
        }
        catch
        {
            return null;
        }
    }

    private static bool EnsureDatabaseReady(
        ProbeResult probe,
        string contentRootPath,
        ILogger logger,
        out string resolvedConnectionString)
    {
        resolvedConnectionString = probe.TargetConnectionString;
        var targetBuilder = new SqlConnectionStringBuilder(probe.TargetConnectionString);
        var databaseName = string.IsNullOrWhiteSpace(targetBuilder.InitialCatalog)
            ? DefaultDatabaseName
            : targetBuilder.InitialCatalog;

        if (probe.DatabaseExists)
        {
            try
            {
                using var connection = new SqlConnection(probe.TargetConnectionString);
                connection.Open();

                if (!HasRequiredSchema(connection))
                {
                    if (!RunSchemaScriptIfFound(connection, contentRootPath, databaseName, logger))
                    {
                        return false;
                    }
                }

                return true;
            }
            catch (SqlException ex)
            {
                logger.LogWarning(
                    ex,
                    "[DevSpot] Failed preparing existing database '{Database}' on '{DataSource}'.",
                    databaseName,
                    targetBuilder.DataSource);
                return false;
            }
        }

        var masterBuilder = new SqlConnectionStringBuilder(targetBuilder.ConnectionString)
        {
            InitialCatalog = "master",
            ConnectTimeout = 5
        };

        try
        {
            using var masterConnection = new SqlConnection(masterBuilder.ConnectionString);
            masterConnection.Open();

            logger.LogInformation(
                "[DevSpot] SQL Server '{DataSource}' is reachable. Initializing database '{Database}'...",
                masterBuilder.DataSource,
                databaseName);

            return RunSchemaScriptIfFound(masterConnection, contentRootPath, databaseName, logger);
        }
        catch (SqlException ex)
        {
            logger.LogWarning(
                ex,
                "[DevSpot] Failed creating or seeding database '{Database}' on '{DataSource}'.",
                databaseName,
                masterBuilder.DataSource);
            return false;
        }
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

    private static bool HasRequiredSchema(SqlConnection connection)
    {
        foreach (var tableName in RequiredTables)
        {
            using var command = new SqlCommand("SELECT OBJECT_ID(@TableName, N'U')", connection);
            command.Parameters.Add("@TableName", System.Data.SqlDbType.NVarChar, 128).Value = tableName;
            var result = command.ExecuteScalar();
            if (result is null || result == DBNull.Value)
            {
                return false;
            }
        }
        return true;
    }

    private static bool RunSchemaScriptIfFound(
        SqlConnection connection,
        string contentRootPath,
        string targetDatabaseName,
        ILogger logger)
    {
        var scriptPath = FindSchemaScript(contentRootPath);
        if (scriptPath is null)
        {
            logger.LogWarning("[DevSpot] Could not find database/DevSpot_CreatorHub.sql to initialize the database.");
            return false;
        }

        var sql = File.ReadAllText(scriptPath);
        if (!string.Equals(targetDatabaseName, DefaultDatabaseName, StringComparison.OrdinalIgnoreCase))
        {
            var escapedLiteral = targetDatabaseName.Replace("'", "''");
            var escapedIdent = "[" + targetDatabaseName.Replace("]", "]]") + "]";
            sql = Regex.Replace(
                sql,
                @"IF\s+DB_ID\(N'DevSpotCreatorHub'\)\s+IS\s+NULL\s+CREATE\s+DATABASE\s+DevSpotCreatorHub;",
                $"IF DB_ID(N'{escapedLiteral}') IS NULL CREATE DATABASE {escapedIdent};",
                RegexOptions.IgnoreCase);
            sql = Regex.Replace(
                sql,
                @"\bUSE\s+DevSpotCreatorHub\s*;",
                $"USE {escapedIdent};",
                RegexOptions.IgnoreCase);
        }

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

        logger.LogInformation(
            "[DevSpot] Database '{Database}' schema and seed data initialized from '{ScriptPath}'.",
            targetDatabaseName,
            scriptPath);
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
