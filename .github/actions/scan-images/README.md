# 🐳 scan-images

Inspects a container image before it is released. It inventories every
package in the image and fails on high and critical vulnerabilities for
which a fix is available, so that every finding can be acted upon. The image
is supplied as a workflow artifact produced by `docker save -o image.tar`.

> ⚠️ Fails when no image artifact is given.

```yaml
- uses: 8bit-industries/actions/.github/actions/scan-images@main
  with:
    # Required. Name of the artifact of this run that holds image.tar.
    artifact: image
```

Configuration: `.github/configs/image-scanner.yaml`
([grype](https://oss.anchore.com/docs/reference/grype/configuration/)). The
default fails on high and critical vulnerabilities for which a fix is
available.

> ⚠️ Retain `fail-on-severity` in a replacement, or the scan never fails.

> ⚠️ Retain `only-fixed` in a replacement, or the scan also fails on
> vulnerabilities that have no fix yet.
