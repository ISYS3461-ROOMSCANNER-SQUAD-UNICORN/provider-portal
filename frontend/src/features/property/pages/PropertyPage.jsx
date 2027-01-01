import { Link } from 'react-router'
import { Plus } from 'lucide-react'
import '../property.css'
import { Alert } from '../components/Alert.jsx'
import { Breadcrumbs } from '../components/Breadcrumbs.jsx'
import { BranchTable } from '../components/BranchTable.jsx'
import { PageHeader } from '../components/PageHeader.jsx'
import useSavedName from '../hooks/useSavedName'

export default function PropertyPage() {
  const savedName = useSavedName()

  return (
    <div className="property-page">
      <Breadcrumbs items={[{ label: 'Properties' }]} />

      <PageHeader
        title="Properties"
        description="Each branch is one property at one address. Add rooms to a branch so customers can book them."
        actions={<Link className="btn btn-primary" to="/properties/new"><Plus aria-hidden="true" />Add branch</Link>}
      />

      {savedName && <Alert variant="success" title={`${savedName} saved.`} />}

      {/* Table: branches */}
      <BranchTable />
    </div>
  )
}
