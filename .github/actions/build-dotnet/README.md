# 🟣 build-dotnet

Restores, builds and tests a .NET solution or project in Release, and keeps
the test results as the artifact `test-results` of the run, also when a
test fails. [job.build.yaml](../../workflows/README.md#-jobbuildyaml) wraps
it as a job, which is the simpler way to use it.

> ⚠️ Fails before the .NET SDK is installed when the project is not a
> `.slnx`, `.sln` or `.csproj` of the repository.

```yaml
- uses: 8bit-industries/actions/.github/actions/build-dotnet@main
  with:
    # Required. The .slnx, .sln or .csproj to build and test.
    project: Example.slnx
    # Optional. The .NET SDK to install. Default: 10.0.x.
    dotnet-version: 10.0.x
```

No configuration file.
