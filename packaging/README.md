# Package managers

Update these after a release is published; take the sha256 values from its `SHA256SUMS.txt`.

- **Scoop** (`scoop/simplelingo.json`): replace `VERSION` and the hash, then copy it to your bucket repository.
  Once it is there, `checkver` and `autoupdate` can follow later releases.
- **winget** (`winget/*.yaml`): set `PackageVersion` in the three files, the version in `InstallerUrl` and `InstallerSha256`.
  Check with `winget validate --manifest packaging/winget`, then send them to microsoft/winget-pkgs (`wingetcreate submit`).
- **Homebrew** (`homebrew/simplelingo.rb`): replace `VERSION` and both hashes, then copy it to your tap.
