# 📦 release-nuget

Packs a .NET solution or project and pushes the packages to the NuGet feed
of the repository owner on GitHub Packages, skipping a version the feed
already holds. The packages are also kept as the artifact `nuget-packages`
of the run. A tag `v1.2.3` publishes version 1.2.3; any other run publishes
the project's own version prefix with `-ci.<run number>` appended.
[job.release.yaml](../../workflows/README.md#-jobreleaseyaml) wraps it as a
job, which is the simpler way to use it.

> ⚠️ Fails before the .NET SDK is installed when the project is not a
> `.slnx`, `.sln` or `.csproj` of the repository.

> ⚠️ Requires a token allowed `packages: write`.

```yaml
- uses: 8bit-industries/actions/.github/actions/release-nuget@main
  with:
    # Required. The .slnx, .sln or .csproj; every packable project in it is
    # packed.
    project: Example.slnx
    # Optional. The .NET SDK to install. Default: 10.0.x.
    dotnet-version: 10.0.x
    # Optional. A token allowed packages: write. Default: the run's own.
    token: ${{ github.token }}
```

No configuration file.
