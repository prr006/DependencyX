export default function About() {
  return (
    <section>
      <h1>About DependencyX</h1>
      <p className="lead">
        DependencyX is a tool for analysing Maven projects. It parses real{' '}
        <code>pom.xml</code> files, extracts declared dependencies and build plugins, and
        checks each one against the latest versions published to Maven Central.
      </p>

      <div className="card">
        <h2>How it works</h2>
        <ol>
          <li>
            The backend parses the <code>pom.xml</code> with Apache Maven's own model reader,
            resolving <code>{'${'}property{'}'}</code> placeholders.
          </li>
          <li>
            Every dependency and plugin is persisted (PostgreSQL in production, H2 as a
            zero-config fallback) along with the raw pom.
          </li>
          <li>
            For each artifact, DependencyX looks up <code>maven-metadata.xml</code> on the
            configured repository and compares the declared version to the latest release.
          </li>
          <li>
            The front-end shows freshness at a glance: up to date, outdated, snapshot,
            managed (version controlled by a BOM/parent) or unknown (metadata unavailable).
          </li>
        </ol>
      </div>

      <div className="card">
        <h2>Status meanings</h2>
        <ul>
          <li>
            <strong>Up to date</strong> — the declared version equals the latest known release.
          </li>
          <li>
            <strong>Outdated</strong> — a newer version exists upstream.
          </li>
          <li>
            <strong>Snapshot</strong> — the declared version is a development snapshot.
          </li>
          <li>
            <strong>Managed</strong> — the version is imported from a parent/BOM and not
            explicitly declared.
          </li>
          <li>
            <strong>Unknown</strong> — the repository metadata could not be reached (offline or
            private artifact).
          </li>
        </ul>
      </div>
    </section>
  );
}
