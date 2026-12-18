import FeatureWorkspace from '../../../shared/components/FeatureWorkspace.jsx'
import { BranchForm } from '../components/BranchForm.jsx'

export default function BranchFormPage() {
  return (
    <div>
      <FeatureWorkspace title="BranchFormPage" description="Branches, rooms, amenities and images." slice="S2" />
      <BranchForm></BranchForm>  
    </div>
  )
}