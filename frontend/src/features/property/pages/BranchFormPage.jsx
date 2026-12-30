import { useParams } from 'react-router'
import FeatureWorkspace from '../../../shared/components/FeatureWorkspace.jsx'
import { BranchForm } from '../components/BranchForm.jsx'

export default function BranchFormPage() {
  const { branchId } = useParams()
  const title = branchId ? "Edit branch" : "Add branch"

  return (
    <div>
      <FeatureWorkspace title={title} description="Branches, rooms, amenities and images." slice="S2" />
      <BranchForm key={branchId ?? 'new'}></BranchForm>  
    </div>
  )
}