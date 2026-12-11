export default function ErrorMessage({ message }: { message: string }) {
  return (
    <div className="error-box" role="alert">
      <strong>Something went wrong.</strong>
      <div>{message}</div>
    </div>
  );
}
