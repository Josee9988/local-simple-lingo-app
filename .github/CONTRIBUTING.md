# **Contributing**

Thanks for helping! For anything bigger than a small fix, please [open an issue](https://github.com/Josee9988/local-simple-lingo-app/issues/new/choose) first so we can agree on the change.

Please note we have a [code of conduct](CODE_OF_CONDUCT.md); please follow it in all your interactions with the project.

## Running it

You need Java 25, Node 22 and Docker (the integration tests start their own PostgreSQL). The [README](../README.md) explains how the project is organised.

```bash
./mvnw verify                 # every test: server, web app and browser, with the coverage checks
npm --prefix frontend test    # only the web app
```

## Pull Request Process

1. Create your branch from `master`.
2. Add or update the tests of what you change, and check that `./mvnw verify` passes.
3. Texts of the interface live in `src/main/resources/static/i18n`: a new one is needed in every language (a test checks it).
4. Update the README and the *Unreleased* section of the [CHANGELOG](../CHANGELOG.md) if people will notice the change. Versions follow [SemVer](https://semver.org/).
5. Do not include real study data or other people's material (books, courses, photographs) in examples or screenshots.

## Translations

`scripts/new-locale.sh <code>` creates the file of a new language; see [documentation/i18n.md](../documentation/i18n.md).

## Issue Report Process

1. Go to the project's issues.
2. Select the template that better fits your issue.
3. Read the instructions carefully and write within the template guidelines.
4. Submit it and wait for support.
