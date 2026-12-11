import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  analyzePom,
  analyzePomFile,
  createProjectFromPom,
  createProjectFromFile,
} from '../api/client';
import type { ProjectDetail } from '../types';
import Spinner from '../components/Spinner';
import ErrorMessage from '../components/ErrorMessage';
import StatsCards from '../components/StatsCards';
import DependencyTable from '../components/DependencyTable';

const EXAMPLE_POM = `<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>com.example</groupId>
  <artifactId>demo</artifactId>
  <version>1.0.0</version>
  <properties>
    <junit.version>5.10.0</junit.version>
  </properties>
  <dependencies>
    <dependency>
      <groupId>org.springframework</groupId>
      <artifactId>spring-core</artifactId>
      <version>5.3.0</version>
    </dependency>
    <dependency>
      <groupId>org.junit.jupiter</groupId>
      <artifactId>junit-jupiter</artifactId>
      <version>\${junit.version}</version>
      <scope>test</scope>
    </dependency>
  </dependencies>
</project>`;

export default function Analyze() {
  const navigate = useNavigate();
  const [name, setName] = useState('');
  const [pomContent, setPomContent] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [result, setResult] = useState<ProjectDetail | null>(null);
  const [loadingAction, setLoadingAction] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const canAnalyze = file !== null || pomContent.trim().length > 0;

  async function runPreview(save: boolean) {
    setError(null);
    setResult(null);
    setLoadingAction(save ? 'save' : 'preview');
    try {
      let data: ProjectDetail;
      if (save) {
        data = file
          ? await createProjectFromFile(name || undefined, file)
          : await createProjectFromPom(name || undefined, pomContent);
        navigate(`/projects/${data.id}`);
        return;
      }
      data = file
        ? await analyzePomFile(name || undefined, file)
        : await analyzePom(name || undefined, pomContent);
      setResult(data);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Analysis failed');
    } finally {
      setLoadingAction(null);
    }
  }

  return (
    <section>
      <h1>Analyze a pom.xml</h1>
      <p className="lead">
        Paste a Maven <code>pom.xml</code>, upload the file, or load the example to see
        DependencyX in action.
      </p>

      <div className="card">
        <label className="field">
          <span>Project name (optional)</span>
          <input
            type="text"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="My analysed project"
          />
        </label>

        <label className="field">
          <span>pom.xml content</span>
          <textarea
            className="pom-input"
            value={pomContent}
            onChange={(e) => {
              setPomContent(e.target.value);
              setFile(null);
            }}
            placeholder="Paste the contents of a pom.xml here…"
            rows={12}
          />
        </label>

        <div className="field-row">
          <label className="file-pick">
            <span>Or upload a file</span>
            <input
              type="file"
              accept=".xml,application/xml,text/xml"
              onChange={(e) => {
                const f = e.target.files?.[0] ?? null;
                setFile(f);
                if (f) setPomContent('');
              }}
            />
          </label>
          <button type="button" className="btn btn-ghost" onClick={() => setPomContent(EXAMPLE_POM)}>
            Load example
          </button>
        </div>

        <div className="cta-row">
          <button
            className="btn btn-primary"
            disabled={!canAnalyze || loadingAction !== null}
            onClick={() => runPreview(false)}
          >
            Analyze (preview)
          </button>
          <button
            className="btn"
            disabled={!canAnalyze || loadingAction !== null}
            onClick={() => runPreview(true)}
          >
            Save as project
          </button>
        </div>

        {loadingAction && <Spinner label="Analysing pom.xml…" />}
        {error && <ErrorMessage message={error} />}
      </div>

      {result && (
        <div className="card">
          <h2>
            Analysis: {result.name}{' '}
            <span className="muted">
              ({result.groupId}:{result.artifactId}
              {result.version ? `:${result.version}` : ''})
            </span>
          </h2>
          <StatsCards stats={result.stats} />
          <h3>Dependencies ({result.dependencies.length})</h3>
          <DependencyTable dependencies={result.dependencies} />
        </div>
      )}
    </section>
  );
}
