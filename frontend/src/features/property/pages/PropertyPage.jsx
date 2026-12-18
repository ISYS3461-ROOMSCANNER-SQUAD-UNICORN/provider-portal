import FeatureWorkspace from '../../../shared/components/FeatureWorkspace.jsx'
import { Link } from 'react-router'
import { BranchTable } from '../components/BranchTable.jsx'
import { Button } from '../components/Button.jsx'

export default function PropertyPage() {
  return (
    <div className="flex flex-col gap-6">
      <FeatureWorkspace title="Properties" description="Branches, rooms, amenities and images." slice="S2" />

      {/* Button: Add branch */}
      <div className="flex justify-end">
        <Button as={Link} to={`/properties/new`}>
          Add branch
        </Button>
      </div>

      {/* Table: branches */}
      <BranchTable />
    </div>
  )
}
