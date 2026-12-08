# Building from source

## Prerequisites

- JDK 11 or newer (the CI build uses Temurin 11). The code is compiled for
  Java 11, the minimum runtime.
- [Apache Maven](https://maven.apache.org/) 3.9 or newer.

## Build

```sh
git clone https://github.com/drhaz/VisualFitsBrowser.git
cd VisualFitsBrowser
mvn package
```

This produces two jars in `target/`:

- `VisualFitsBrowser-<version>.jar` — project classes only;
- `VisualFitsBrowser-<version>-jar-with-dependencies.jar` — the runnable jar
  distributed in releases.

Run it with:

```sh
java -jar target/VisualFitsBrowser-*-jar-with-dependencies.jar
```

or straight from Maven:

```sh
mvn compile exec:java
```

## Tests

```sh
mvn test
```

The tests use JUnit 4 and need no display (they run headless). `FITSTextCommentSQLITEImpTest` exercises the
comment database and writes a `temp.db` file into the working directory.

## Working in an IDE

Import the project as a Maven project (IntelliJ IDEA: *File → Open* and select
`pom.xml`; Eclipse: *Import → Existing Maven Project*). The main class is
`org.cowjumping.VisualFitsBrowser.VisualFitsBrowserApp`.

Resources (icons, LaTeX templates, log4j configuration, the version file) live in
`src/main/java/resources/` rather than `src/main/resources/`; `pom.xml` points
Maven at that directory and enables filtering so that `${project.version}` is
filled into `resources/properties`.

## Documentation

This documentation lives in `docs/` and is built with
[MkDocs](https://www.mkdocs.org/) and the Material theme. To preview it locally:

```sh
pip install -r docs/requirements.txt
mkdocs serve
```

then open <http://127.0.0.1:8000>. API documentation (Javadoc) is generated with
`mvn javadoc:javadoc` into `target/site/apidocs`.

When you change user-visible behaviour, update the matching page in `docs/` in the
same pull request.
