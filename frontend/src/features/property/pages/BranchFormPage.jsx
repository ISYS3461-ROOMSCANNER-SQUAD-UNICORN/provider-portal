import { useParams } from 'react-router'
import '../property.css'
import { Breadcrumbs } from '../components/Breadcrumbs.jsx'
import { BranchForm } from '../components/BranchForm.jsx'
import { PageHeader } from '../components/PageHeader.jsx'

export default function BranchFormPage() {
  const { branchId } = useParams()
  const isEdit = Boolean(branchId)
  const title = isEdit ? 'Edit branch' : 'Add branch'
  const description = isEdit
    ? 'Changes show on the Customer Portal right away.'
    : 'A branch is one property at one address. You add rooms to it next.'

  return (
    <div className="pp-root pp:flex pp:flex-col pp:gap-6">
      <Breadcrumbs items={[{ label: 'Properties', to: '/properties' }, { label: title }]} />
      <PageHeader title={title} description={description} />
      <BranchForm key={branchId ?? 'new'}></BranchForm>
    </div>
  )
}
