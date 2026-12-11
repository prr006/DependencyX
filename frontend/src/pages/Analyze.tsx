import { useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  analyzePom,
  analyzePomFile,
  createProjectFromPom,
  createProjectFromFile,
  getApiErrorMessage,
  MAX_POM_BYTES,
  MAX_PROJECT_NAME_LENGTH,
} from '../api/client';
import type { ProjectDetail } from '../types';
import Spinner from '../components/Spinner';
import ErrorMessage from '../components/ErrorMessage';
import StatsCards from '../components/StatsCards';
import DependencyGraph from '../components/DependencyGraph';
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
    <dependency>
      <groupId>com.fasterxml.jackson.core</groupId>
      <artifactId>jackson-databind</artifactId>
      <version>2.15.0</version>
      <optional>true</optional>
    </dependency>
  </dependencies>
</project>`;

export default function Analyze() {
  const navigate = useNavigate();
  const fileInputRef = useRef<HTMLInputElement>(null);
  const [name, setName] = useState('');
  const [pomContent, setPomContent] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [result, setResult] = useState<ProjectDetail | null>(null);
  const [loadingAction, setLoadingAction] = useState<'preview' | 'save' | null>(null);
  const [error, setError] = useState<string | null>(null);

  const canAnalyze = file !== null || pomContent.trim().length > 0;

  function clearSelectedFile() {
    setFile(null);
    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
  }

  function loadExample() {
    clearSelectedFile();
    setPomContent(EXAMPLE_POM);
    setResult(null);
    setError(null);
  }

  function handlePomChange(value: string) {
    setPomContent(value);
    setResult(null);
    if (value.trim().length > 0) {
      clearSelectedFile();
    }
  }

  function handleFileChange(selected: File | null) {
    setError(null);
    setResult(null);
    if (!selected) {
      setFile(null);
      return;
    }
    if (selected.size > MAX_POM_BYTES) {
      clearSelectedFile();
      setError('The selected file is too large. The maximum size is 5 MB (5,000,000 bytes).');
      return;
    }
    setFile(selected);
    setPomContent('');
  }

  function validateInput(): string | null {
    if (!file && pomContent.trim().length === 0) {
      return 'Paste a pom.xml, upload a file, or load the example first.';
    }
    if (name.trim().length > MAX_PROJECT_NAME_LENGTH) {
      return `Project name must be ${MAX_PROJECT_NAME_LENGTH} characters or fewer.`;
    }
    return null;
  }

  async function runPreview(save: boolean) {
    const validationError = validateInput();
    if (validationError) {
      setError(validationError);
      return;
    }

    setError(null);
    setResult(null);
    setLoadingAction(save ? 'save' : 'preview');
    const normalizedName = name.trim() || undefined;
    const activeFile = file;

    try {
      if (save) {
        const data = activeFile
          ? await createProjectFromFile(normalizedName, activeFile)
          : await createProjectFromPom(normalizedName, pomContent);
        if (data.id != null) {
          navigate(`/projects/${data.id}`);
        } else {
          navigate('/projects');
        }
        return;
      }

      const data = activeFile
        ? await analyzePomFile(normalizedName, activeFile)
        : await analyzePom(normalizedName, pomContent);
      setResult(data);
    } catch (requestError) {
      setError(getApiErrorMessage(requestError, 'The pom.xml could not be analysed.'));
    } finally {
      setLoadingAction(null);
    }
  }

  return (
    <section>
      <div className="page-heading">
        <div>
          <p className="eyebrow">Analyze</p>
          <h1>Analyze a pom.xml</h1>
          <p className="lead">
            Paste a Maven <code>pom.xml</code>, upload the file, or load the example to see
            DependencyX in action. Version lookups are best-effort; the analysis still works
            offline.
          </p>
        </div>
      </div>

      <div className="card" aria-busy={loadingAction !== null}>
        <div className="form-grid">
          <label className="field">
            <span>Project name (optional)</span>
            <input
              type="text"
              value={name}
              maxLength={MAX_PROJECT_NAME_LENGTH}
              onChange={(event) => setName(event.target.value)}
              placeholder="My analysed project"
            />
            <small className="field-hint">
              Defaults to the pom&apos;s name or artifactId.
            </small>
          </label>

          <label className="field">
            <span>pom.xml content</span>
            <textarea
              className="pom-input"
              value={pomContent}
              onChange={(event) => handlePomChange(event.target.value)}
              placeholder="Paste the contents of a pom.xml here…"
              rows={14}
              spellCheck={false}
            />
            <small className="field-hint">Maximum 5 MB.</small>
          </label>
        </div>

        <div className="field-row">
          <label className="file-pick">
            <span>Or upload a file</span>
            <input
              ref={fileInputRef}
              type="file"
              accept=".xml,application/xml,text/xml"
              onChange={(event) => handleFileChange(event.target.files?.[0] ?? null)}
            />
          </label>
          {file && (
            <span className="file-chip">
              {file.name}
              <button type="button" className="link-button" onClick={clearSelectedFile}>
                Remove
              </button>
            </span>
          )}
          <button type="button" className="btn btn-ghost" onClick={loadExample}>
            Load example
          </button>
        </div>

        <div className="cta-row">
          <button
            type="button"
            className="btn btn-primary"
            disabled={!canAnalyze || loadingAction !== null}
            onClick={() => runPreview(false)}
          >
            {loadingAction === 'preview' ? 'Analysing…' : 'Analyze (preview)'}
          </button>
          <button
            type="button"
            className="btn"
            disabled={!canAnalyze || loadingAction !== null}
            onClick={() => runPreview(true)}
          >
            {loadingAction === 'save' ? 'Saving…' : 'Save as project'}
          </button>
        </div>

        {loadingAction && (
          <Spinner
            label={
              loadingAction === 'save'
                ? 'Saving project and checking versions…'
                : 'Analysing pom.xml and checking versions…'
            }
          />
        )}
        {error && <ErrorMessage message={error} />}
      </div>

      {result && (
        <div className="card result-card">
          <div className="card-heading">
            <div>
              <p className="eyebrow">Analysis result</p>
              <h2>{result.name}</h2>
              <p className="project-coord">
                {result.groupId ?? '?'}:{result.artifactId ?? '?'}
                {result.version ? `:${result.version}` : ''} · {result.packaging ?? 'jar'}
              </p>
            </div>
            <span className="badge badge-muted">{result.dependencies.length} artifacts</span>
          </div>
          <StatsCards stats={result.stats} />
          <DependencyGraph project={result} />
          <h3>Dependencies</h3>
          <DependencyTable dependencies={result.dependencies} />
        </div>
      )}
    </section>
  );
}
