import { Link } from 'react-router'
import { Building2, Plus } from 'lucide-react'
import useGetBranches from '../hooks/useGetBranches'
import { Alert } from './Alert'
import { BranchTableRow } from './BranchTableRow'
import LoadingSkeleton from './LoadingSkeleton'

export function BranchTable() {
  const { branches, loading, error, retry } = useGetBranches()

  if (loading) {
    return <LoadingSkeleton label="Loading branches" />
  }

  if (error) {
    return (
      <Alert title="Couldn't load your branches.">
        Check your connection and try again.
        <button type="button" className="btn btn-sm" onClick={retry}>Try again</button>
      </Alert>
    )
  }

  if (branches.length === 0) {
    return (
      <section className="card">
        <div className="empty">
          <span className="ico"><Building2 aria-hidden="true" /></span>
          <h2>No branches yet</h2>
          <p>Add your first branch, then add rooms to it. Branches can be in the USA or Canada.</p>
          <Link className="btn" to="/properties/new"><Plus aria-hidden="true" />Add branch</Link>
        </div>
      </section>
    )
  }

  return (
    <section className="card table-wrap">
      <table className="table">
        <thead>
          <tr>
            <th>Branch</th>
            <th>Address</th>
            <th>Time zone</th>
            <th className="r">Rooms</th>
            <th aria-label="Actions" />
          </tr>
        </thead>
        <tbody>
          {branches.map((branch) => <BranchTableRow key={branch.id} branch={branch} />)}
        </tbody>
      </table>
    </section>
  )
}
