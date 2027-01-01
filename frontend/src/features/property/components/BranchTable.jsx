import useGetBranches from '../hooks/useGetBranches'
import { BranchTableRow } from './BranchTableRow'
import { Button } from './Button'
import LoadingSkeleton from './LoadingSkeleton'

// Table rows are borderless inside a white section, with inset separators (mock's .table)
const TABLE_BODY =
  'pp:[&>tr+tr>td]:border-t pp:[&>tr+tr>td]:border-line ' +
  'pp:[&>tr:hover>td]:bg-raised pp:[&_td]:px-5 pp:[&_td]:py-5 pp:[&_td]:align-middle ' +
  'pp:[&>tr>td:first-child]:pl-8 pp:[&>tr>td:last-child]:pr-8'

const TABLE_HEAD = 'pp:text-[13px] pp:font-medium pp:text-text-2'

export function BranchTable() {
  const { branches, loading, error, retry } = useGetBranches()

  if (loading) {
    return <LoadingSkeleton />
  }

  if (error) {
    return (
      <section role="alert" className="pp:rounded-[12px] pp:bg-card pp:p-6" data-state="error">
        <p className="pp:mb-3 pp:text-text">
          <strong className="pp:font-semibold">Couldn't load your branches.</strong> Check your connection and try again.
        </p>
        <Button type="button" variant="secondary" onClick={retry}>
          Try again
        </Button>
      </section>
    )
  }

  if (branches.length === 0) {
    return (
      <section className="pp:rounded-[12px] pp:bg-card pp:py-16 pp:text-center" data-state="empty">
        <p className="pp:text-[16px] pp:text-text-2">No branches yet. Add one above to get started!</p>
      </section>
    )
  }

  return (
    <section className="pp:overflow-x-auto pp:rounded-[12px] pp:bg-card" data-state="ready">
      <table className="pp:w-full pp:border-collapse pp:text-left pp:text-[16px] pp:text-text pp:[font-variant-numeric:tabular-nums]">
        <thead className={TABLE_HEAD}>
          <tr>
            <th className="pp:px-5 pp:pb-3 pp:pt-6 pp:pl-8 pp:font-medium">Branch</th>
            <th className="pp:px-5 pp:pb-3 pp:pt-6 pp:font-medium">Address</th>
            <th className="pp:px-5 pp:pb-3 pp:pt-6 pp:font-medium">City</th>
            <th className="pp:px-5 pp:pb-3 pp:pt-6 pp:font-medium">Time zone</th>
            <th className="pp:px-5 pp:pb-3 pp:pt-6 pp:pr-8 pp:text-right pp:font-medium">Actions</th>
          </tr>
        </thead>
        <tbody className={TABLE_BODY}>
          {branches.map((branch) => (
            <BranchTableRow key={branch.id} branch={branch} />
          ))}
        </tbody>
      </table>
    </section>
  )
}
