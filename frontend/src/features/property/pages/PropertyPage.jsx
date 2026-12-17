import FeatureWorkspace from '../../../shared/components/FeatureWorkspace.jsx'
import { Link } from 'react-router'
import { BranchTable } from '../components/BranchTable.jsx'
import { Button } from '../components/Button.jsx'

export default function PropertyPage() {
  return (
    <div>
      <FeatureWorkspace title="Properties" description="Branches, rooms, amenities and images." slice="S2" />
      <Button>
        <Link to={`/properties/new`}>Add branch</Link>
      </Button>
      <BranchTable></BranchTable>
    </div>
  )
}
