import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import FeatureWorkspace from '../../../shared/components/FeatureWorkspace.jsx'
import { Alert } from '../components/Alert.jsx'
import { BranchTable } from '../components/BranchTable.jsx'
import { Button } from '../components/Button.jsx'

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
    <div className="flex flex-col gap-6">
      <FeatureWorkspace title="Properties" description="Branches, rooms, amenities and images." slice="S2" />

      {/* Success message (sent from Branch form) */}
      {successMessage && (
        <Alert variant="success" onDismiss={() => setSuccessMessage(null)}>
          {successMessage}
        </Alert>
      )}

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