export default function Stars({ value }) {
  return <span className="rating" style={{ '--r': value }} role="img" aria-label={`Rated ${value} out of 5`} />
}
