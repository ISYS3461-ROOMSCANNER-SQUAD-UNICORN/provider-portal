import useGetBranches from '../hooks/useGetBranches'
import { BranchTableRow } from './BranchTableRow'

export function BranchTable() {
    // Hook
    const { branches, fetchBranches } = useGetBranches()

    if (branches.length === 0) {
      return (
        <p className="text-center text-zinc-500 py-12">
          No branches yet. Add one above to get started!
        </p>
      )
    }

    return (
      <section className="card table-wrap" data-state="ready">
        <table className="table">
          <thead>
            <tr>
              <th>Branch</th>
              <th>Address</th>
              <th>City</th>
              <th className="r">Time zone</th>
              <th aria-label="Actions"></th>
            </tr>
          </thead>
          <tbody>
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