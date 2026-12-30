import { useState } from 'react'
import { useNavigate } from 'react-router'
import useGetBranch from './useGetBranch'
import useGetCountries from './useGetCountries'
import useGetCities from './useGetCities'
import { createBranch, updateBranch } from '../api/branches'

const EMPTY_BRANCH = { name: '', address: '', countryCode: '', cityId: '', cityName: '' }

// Input validation error messages
function validate(values, isEdit) {
  const errors = {}
  if (!values.name.trim()) errors.name = 'Enter a branch name so you can tell branches apart.'
  if (!values.address.trim()) errors.address = 'Enter the street address.'
  // Country and city are only locked when editing a branch that has room listings
  const locationLocked = isEdit && values.hasRoomListings
  if (!locationLocked) {
    if (!values.countryCode) errors.countryCode = 'Choose a country.'
    if (!values.cityId) errors.cityId = 'Choose a city from the list.'
  }
  return errors
}

// Basic error messages
function errorMess(error) {
  if (!error) return 'An unexpected error occurred.'
  if (!error.status) return 'Unable to connect to the server. Please try again.'
  if (error.status >= 500) return 'Server error. Please try again later.'
  if (error.status >= 400) return error.message || 'Please check your inputs.'

  return 'An unexpected error occurred.'
}

export default function useBranchForm(branchId) {
  const navigate = useNavigate()
  const isEdit = Boolean(branchId)

  // Get branch info for edit mode
  const { branch, loading, error: branchError } = useGetBranch(branchId)
  // Field input edits 
  const [inputEdits, setInputEdits] = useState({})
  // Values in input fields - default empty, prefilled with branch info in edit mode
  const values = { ...(branch ?? EMPTY_BRANCH), ...inputEdits } // Updates everytime inputEdits updates
  
  // Countries and cities for the dropdowns. Only needed in add mode (they are locked when editing).
  const { countries, error: countriesError } = useGetCountries(!(isEdit && values.hasRoomListings))
  const { cities, error: citiesError } = useGetCities((isEdit && values.hasRoomListings) ? '' : values.countryCode)
  
  // One error for the whole form: whichever of the three requests failed first
  const error = branchError ?? countriesError ?? citiesError

  // Submission status
  const [submitted, setSubmitted] = useState(false)
  const [submitError, setSubmitError] = useState('')
  // 
  const [saving, setSaving] = useState(false)

  // Input validation errors
  const errors = validate(values, isEdit)
  // Input validation error count
  const fieldErrorCount = Object.keys(errors).length

  // Only show errors after the user has tried to save
  const fieldErrors = submitted ? errors : {}

  function handleChange(e) {
    const { name, value } = e.target

    // Changing the country clears the city, because the city list changes
    if (name === 'countryCode') {
      setInputEdits((v) => ({ ...v, countryCode: value, cityId: '' }))
    } else {
      setInputEdits((v) => ({ ...v, [name]: value }))
    }
  }

  async function handleSubmit(e) {
    e.preventDefault()
    setSubmitted(true)
    setSubmitError('')
    
    // Input field validation
    if (fieldErrorCount > 0) return

    setSaving(true)
    try {
      let successMessage = null
      const branchValues = {
          name: values.name, 
          address: values.address, 
          cityId: values.cityId 
      }
      // Add mode: call service createBrach()
      if (!isEdit) {
        await createBranch(branchValues)
        successMessage = `Branch ${values.name} created successfully!`
      // Edit mode: call service updateBranch()
      } else {
        await updateBranch(branchId, branchValues)
        successMessage = `Branch ${values.name} updated successfully!`
      }
      navigate('/properties', {
        state: {
          successMessage: successMessage
        }
      })
    } catch(err) {
      // console.log(err)
      setSubmitError(errorMess(err))
    } finally {
      setSaving(false)
    }
  }

  return { 
    values, fieldErrors, fieldErrorCount, submitted, submitError, saving, isEdit, loading, error,
    countries, cities,
    handleChange, handleSubmit 
  }
}