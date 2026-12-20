import useGetBranches from '../hooks/useGetBranches'
import { BranchTableRow } from './BranchTableRow'
import { Button } from './Button'

export function BranchTable() {
  const { branches, loading, error, retry } = useGetBranches()

  if (loading) {
    return (
      <section
        className="flex animate-pulse flex-col gap-3 rounded-xl bg-[var(--surface)] p-6"
        aria-busy="true"
        aria-label="Loading branches"
        data-state="loading"
      >
        <span className="h-4 w-2/5 rounded bg-[var(--fill)]" />
        <span className="h-4 rounded bg-[var(--fill)]" />
        <span className="h-4 w-5/6 rounded bg-[var(--fill)]" />
      </section>
    )
  }

  if (error) {
    return (
      <section role="alert" className="rounded-xl bg-[var(--surface)] p-6" data-state="error">
        <p className="mb-3">
          <strong>Couldn't load your branches.</strong> Check your connection and try again.
        </p>
        <Button type="button" variant="secondary" onClick={retry}>
          Try again
        </Button>
      </section>
    )
  }

  if (branches.length === 0) {
    return (
      <p className="py-12 text-center text-base text-[var(--text-secondary)]" data-state="empty">
        No branches yet. Add one above to get started!
      </p>
    )
  }

  return (
    <section className="overflow-x-auto rounded-xl bg-[var(--surface)]" data-state="ready">
      <table className="w-full border-collapse text-left text-base text-[var(--text)]">
        <thead>
          <tr className="border-b border-[var(--separator)] text-[13px] font-medium text-[var(--text-secondary)]">
            <th className="px-6 py-4">Branch</th>
            <th className="px-6 py-4">Address</th>
            <th className="px-6 py-4">Time zone</th>
            <th className="px-6 py-4">Actions</th>
          </tr>
        </thead>
        <tbody className="[&>tr]:border-b [&>tr]:border-[var(--separator)] [&>tr:last-child]:border-b-0 [&>tr:hover]:bg-[var(--fill)] [&_td]:px-6 [&_td]:py-4 [&_td]:align-middle">
          {branches.map((branch) => (
            <BranchTableRow key={branch.id} branch={branch} />
          ))}
        </tbody>
      </table>
    </section>
  )
}