# 0004. Connection file in JSON, files found in the class path

- Date: 2026-12-06
- Status: Accepted

## Context

TRXApp connects to two local SQL Server databases: `msfx` (its own) and
`sql_cma_qlt` (large CMA tables for tests). The connection data has to live
somewhere the application can read at startup, and the environment must be
portable through Git. Earlier developments used XML property files.

## Decision

- The connections are in a JSON file, `java/res/trx/cn/connections.json`,
  read with the library's `util.json`: per engine its alias, description,
  adapter, connection string, user, password and schemas. It is committed
  because everything in it is local; production credentials will never be.
- Files the code reads are never named by a path relative to the working
  directory. Their folder is added to the class path at startup (the launch
  configuration adds `java/res`), and they are found with
  `util.Files.findFileFromClassPath`.
- Files are read with `BufferedReader` on a `FileReader`, without `java.nio`.

## Alternatives considered

- **The earlier XML format**, readable with `java.util.Properties`: a list of
  schemas fits a JSON array better, and the JSON reader already exists.
- **Paths relative to the working directory**: they break as soon as the
  application starts from another folder or is deployed.

## Consequences

- A deployment adds its own folder to the class path to provide another
  connection file, with no code change.
- A production deployment will need a different way to provide credentials.
