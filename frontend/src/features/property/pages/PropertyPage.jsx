import FeatureWorkspace from '../../../shared/components/FeatureWorkspace.jsx'
import { BranchTable } from '../components/BranchTable.jsx'

export default function PropertyPage() {
  return (
    <div>
      <FeatureWorkspace title="Properties" description="Branches, rooms, amenities and images." slice="S2" />
      <BranchTable></BranchTable>
    </div>
  )
}
