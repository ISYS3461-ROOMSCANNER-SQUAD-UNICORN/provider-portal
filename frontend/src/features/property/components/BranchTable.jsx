import useGetBranches from '../hooks/useGetBranches'
import { BranchTableRow } from './BranchTableRow'

export function BranchTable() {
    // Hook
    const { branches, fetchBranches } = useGetBranches()

    if (branches.length === 0) {
      return (
        <p className="py-12 text-center text-base text-[var(--text-secondary)]">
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
              <th className="px-6 py-4">City</th>
              <th className="px-6 py-4">Time zone</th>
              <th className="px-6 py-4">Actions</th>
            </tr>
          </thead>
          <tbody className="[&>tr]:border-b [&>tr]:border-[var(--separator)] [&>tr:last-child]:border-b-0 [&>tr:hover]:bg-[var(--fill)] [&_td]:px-6 [&_td]:py-4 [&_td]:align-middle">
            {
              branches.map((branch) => {
                return (<BranchTableRow 
                    key={branch.id} 
                    branch={branch} 
                    reloadTableFunction={fetchBranches} 
                />)
              })
            }
          </tbody>
        </table>
      </section>
    )
}