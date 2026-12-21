import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import useGetBranch from './useGetBranch'

const EMPTY_BRANCH = { name: '', address: '', countryCode: '', cityId: '', cityName: '' }

// Input validation error messages
function validate(values, isEdit) {
  const errors = {}
  if (!values.name.trim()) errors.name = 'Enter a branch name so you can tell branches apart.'
  if (!values.address.trim()) errors.address = 'Enter the street address.'
  if (!isEdit) {
    if (!values.countryCode) errors.countryCode = 'Choose a country.'
    if (!values.cityId) errors.cityId = 'Choose a city from the list.'
  }
  return errors
}

export default function useBranchForm(branchId) {
  const navigate = useNavigate()
  const isEdit = Boolean(branchId)
  const { branch, loading, error } = useGetBranch(branchId)

  // Pre-filled values for form
  const [values, setValues] = useState(EMPTY_BRANCH)
  // 
  const [submitted, setSubmitted] = useState(false)
  // 
  const [saving, setSaving] = useState(false)

  // Edit mode: fill the form once the branch is loaded
  useEffect(() => {
    if (branch) setValues(branch)
  }, [branch])

  // Input validation errors
  const errors = validate(values)
  const errorCount = Object.keys(errors).length

  // Only show errors after the user has tried to save
  const fieldErrors = submitted ? errors : {}

  function handleChange(e) {
    const { name, value } = e.target

    // Changing the country clears the city, because the city list changes
    if (name === 'countryCode') {
      setValues((v) => ({ ...v, countryCode: value, cityId: '' }))
    } else {
      setValues((v) => ({ ...v, [name]: value }))
    }
  }

  async function handleSubmit(e) {
    e.preventDefault()
    setSubmitted(true)

    if (errorCount > 0) return

    setSaving(true)
    try {
      // TODO: create (POST) or update (PUT) the branch when the backend is ready.
      // Send { name, address, cityId } (the country comes from the city).
      navigate('/properties')
    } finally {
      setSaving(false)
    }
  }

  return { values, fieldErrors, errorCount, submitted, saving, isEdit, handleChange, handleSubmit }
}
