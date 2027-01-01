export default function LoadingSkeleton() {
  return (
    <div
      className="pp:flex pp:animate-pulse pp:flex-col pp:gap-4 pp:rounded-[12px] pp:bg-card pp:p-8"
      aria-busy="true"
      aria-label="Loading"
    >
      <span className="pp:h-11 pp:rounded-[10px] pp:bg-fill" />
      <span className="pp:h-11 pp:rounded-[10px] pp:bg-fill" />
      <span className="pp:h-11 pp:w-2/3 pp:rounded-[10px] pp:bg-fill" />
    </div>
  )
}
