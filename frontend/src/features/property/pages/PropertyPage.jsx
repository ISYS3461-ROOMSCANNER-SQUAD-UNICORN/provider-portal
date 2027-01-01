import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { Plus } from 'lucide-react'
import '../property.css'
import { Alert } from '../components/Alert.jsx'
import { Breadcrumbs } from '../components/Breadcrumbs.jsx'
import { BranchTable } from '../components/BranchTable.jsx'
import { Button } from '../components/Button.jsx'
import { PageHeader } from '../components/PageHeader.jsx'

export default function PropertyPage() {
  const location = useLocation()
  const navigate = useNavigate()

  // Branch form sends a message here after saving (location state)
  // Copy to new state successMessage
  const [successMessage, setSuccessMessage] = useState(() => location.state?.successMessage ?? null)

  // Then clear from location so page refresh doesn't show it again if no new location.state.successMessage
  useEffect(() => {
    if (location.state?.successMessage) {
      navigate(location.pathname, {
        replace: true,
        state: null
      })
    }
  }, [location, navigate])

  return (
    <div className="pp-root pp:flex pp:flex-col pp:gap-6">
      <Breadcrumbs items={[{ label: 'Properties' }]} />

      <PageHeader
        title="Properties"
        description="Each branch is one property at one address. Add rooms to a branch so customers can book them."
        actions={
          <Button as={Link} to="/properties/new">
            <Plus aria-hidden="true" />
            Add branch
          </Button>
        }
      />

      {/* Success message (sent from Branch form) */}
      {successMessage && (
        <Alert variant="success" onDismiss={() => setSuccessMessage(null)}>
          {successMessage}
        </Alert>
      )}

      {/* Table: branches */}
      <BranchTable />
    </div>
  )
}
