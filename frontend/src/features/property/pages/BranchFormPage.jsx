import { useParams } from 'react-router'
import '../property.css'
import { Breadcrumbs } from '../components/Breadcrumbs.jsx'
import { BranchForm } from '../components/BranchForm.jsx'
import { PageHeader } from '../components/PageHeader.jsx'
import useGetBranch from '../hooks/useGetBranch'

export default function BranchFormPage() {
  const { branchId } = useParams()
  const saved = useGetBranch(branchId) // in add mode this loads nothing
  const isEdit = Boolean(branchId)

  return (
    <div className="property-page">
      <Breadcrumbs
        items={[
          { label: 'Properties', to: '/properties' },
          { label: isEdit ? `Edit ${saved.branch?.name ?? 'branch'}` : 'New branch' },
        ]}
      />
      <PageHeader
        title={isEdit ? 'Edit branch' : 'Add branch'}
        description={isEdit
          ? 'Changes show on the Customer Portal right away.'
          : 'A branch is one property at one address. You add rooms to it next.'}
      />
      <BranchForm key={branchId ?? 'new'} saved={saved} />
    </div>
  )
}
