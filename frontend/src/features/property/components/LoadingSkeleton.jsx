export default function LoadingSkeleton() {
  return (
    <div
      className="flex animate-pulse flex-col gap-4 rounded-xl border border-[#dfe6e6] bg-white p-8"
      aria-busy="true"
      aria-label="Loading"
    >
      <span className="h-11 rounded bg-gray-200" />
      <span className="h-11 rounded bg-gray-200" />
      <span className="h-11 w-2/3 rounded bg-gray-200" />
    </div>
  )
}