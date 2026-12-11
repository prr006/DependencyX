export default function About() {
  return (
    <section>
      <div className="page-heading">
        <div>
          <p className="eyebrow">About</p>
          <h1>What DependencyX does</h1>
          <p className="lead">
            DependencyX is a Maven dependency inventory and freshness checker. It parses real{' '}
            <code>pom.xml</code> files, extracts declared dependencies, scopes and build plugins,
            and compares each version with the latest release published to Maven Central.
          </p>
        </div>
      </div>

      <div className="card">
        <h2>Supported capabilities</h2>
        <ul className="feature-list">
          <li>
            <strong>Real Maven parsing.</strong> The backend uses Apache Maven&apos;s own model
            reader, not a regular-expression approximation.
          </li>
          <li>
            <strong>Direct dependencies and build plugins.</strong> Both are extracted, labelled,
            and included in the analysis.
          </li>
          <li>
            <strong>Property resolution.</strong> Placeholders such as{' '}
            <code>{'${project.version}'}</code> are resolved against the pom&apos;s properties and
            built-in project coordinates.
          </li>
          <li>
            <strong>Profiles.</strong> Dependencies from profiles marked{' '}
            <code>activeByDefault</code> are included.
          </li>
          <li>
            <strong>Scope and optional flags.</strong> Test, provided, runtime and other scopes are
            preserved, along with <code>optional</code>.
          </li>
          <li>
            <strong>Maven-aware version ordering.</strong> Version comparisons use Maven&apos;s
            <code>ComparableVersion</code> implementation.
          </li>
          <li>
            <strong>Persistent projects.</strong> Save, list, search, refresh and delete analyses;
            H2 works locally and PostgreSQL is supported for production.
          </li>
          <li>
            <strong>Interactive direct-dependency graph.</strong> Explore the project root,
            declared dependencies and build plugins with status colours, selection details,
            zooming, panning and fit-to-view controls.
          </li>
          <li>
            <strong>Graceful offline mode.</strong> If Maven Central is unavailable, analysis still
            completes and affected versions are marked unknown.
          </li>
        </ul>
      </div>

      <div className="card">
        <h2>Status meanings</h2>
        <ul className="feature-list">
          <li>
            <strong>Up to date</strong> — the declared version equals the latest release known to
            the configured repository.
          </li>
          <li>
            <strong>Outdated</strong> — a newer release exists upstream.
          </li>
          <li>
            <strong>Snapshot</strong> — the declared version is a development snapshot.
          </li>
          <li>
            <strong>Managed</strong> — no concrete version is declared, so it is presumably
            supplied by a parent or BOM.
          </li>
          <li>
            <strong>Unknown</strong> — repository metadata could not be reached, or the artifact
            has no public metadata.
          </li>
        </ul>
      </div>

      <div className="card limitations-card">
        <h2>Known limitations</h2>
        <ul className="feature-list">
          <li>
            <strong>No parent or BOM inheritance resolution.</strong> Dependencies whose versions
            come from a parent or <code>dependencyManagement</code> are shown as managed, not
            resolved by downloading the parent.
          </li>
          <li>
            <strong>No transitive dependency resolution.</strong> The graph displays only the
            direct declarations in the supplied pom; transitive dependencies are not fetched.
          </li>
          <li>
            <strong>No CVE scanning.</strong> DependencyX reports freshness only. &ldquo;Up to
            date&rdquo; does not mean free of vulnerabilities.
          </li>
          <li>
            <strong>Public metadata only.</strong> Private repositories and credentials are not
            configured out of the box.
          </li>
          <li>
            <strong>Single-user local application.</strong> There is no authentication or
            multi-tenant project separation.
          </li>
        </ul>
      </div>
    </section>
  );
}
