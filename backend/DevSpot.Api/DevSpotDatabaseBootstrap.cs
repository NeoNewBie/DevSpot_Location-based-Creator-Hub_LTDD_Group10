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

        var probeResult = FindFirstReachableCandidate(candidates);
        if (probeResult is not null &&
            EnsureDatabaseReady(probeResult, environment.ContentRootPath, logger, out var resolvedConnectionString))
        {
            configuration["ConnectionStrings:DevSpot"] = resolvedConnectionString;
            var info = new SqlConnectionStringBuilder(resolvedConnectionString);
            logger.LogInformation(
                "[DevSpot] Using SQL Server '{DataSource}', database '{Database}'.",
                info.DataSource,
                info.InitialCatalog);
            return;
        }

        logger.LogWarning(
            "[DevSpot] Could not connect to any local SQL Server instance. " +
            "Ensure SQL Server is running or set ConnectionStrings:DevSpot in backend/DevSpot.Api/appsettings.Local.json.");
    }

    private sealed record ProbeResult(string TargetConnectionString, bool DatabaseExists);

    private static ProbeResult? FindFirstReachableCandidate(List<string> candidates)
    {
        if (candidates.Count == 0)
        {
            return null;
        }

        using var cts = new CancellationTokenSource();
        var pending = candidates
            .Select(candidate => Task.Run(() => ProbeCandidate(candidate, cts.Token), cts.Token))
            .ToList();

        while (pending.Count > 0)
        {
            var completed = Task.WhenAny(pending).GetAwaiter().GetResult();
            pending.Remove(completed);

            if (completed.Status == TaskStatus.RanToCompletion && completed.Result is not null)
            {
                cts.Cancel();
                return completed.Result;
            }
        }

        return null;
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

        if (probe.DatabaseExists)
        {
            try
            {
                using var connection = new SqlConnection(probe.TargetConnectionString);
                connection.Open();

                if (!HasUsersTable(connection))
                {
                    RunSchemaScriptIfFound(connection, contentRootPath, logger);
                }

                return true;
            }
            catch (SqlException)
            {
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
                targetBuilder.InitialCatalog);

            return RunSchemaScriptIfFound(masterConnection, contentRootPath, logger);
        }
        catch (SqlException)
        {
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
