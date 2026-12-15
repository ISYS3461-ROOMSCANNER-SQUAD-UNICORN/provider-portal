const object = value => value !== null && typeof value === 'object' && !Array.isArray(value)
const text = value => typeof value === 'string' && value.trim().length > 0
const integer = (value, minimum = 0) => Number.isInteger(value) && value >= minimum
const utc = value => typeof value === 'string' && /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d{1,3})?Z$/.test(value)
  && Number.isFinite(Date.parse(value)) && new Date(value).toISOString().slice(0, 19) === value.slice(0, 19)
const date = value => typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)
  && Number.isFinite(Date.parse(value)) && new Date(value).toISOString().slice(0, 10) === value
const money = value => object(value) && typeof value.amount === 'number' && Number.isFinite(value.amount)
  && value.amount >= 0 && Math.abs(value.amount * 100 - Math.round(value.amount * 100)) < 1e-7 && value.currency === 'USD'
const nullableText = value => value === null || text(value)
const payoutStatus = value => ['PENDING', 'SUCCEEDED', 'FAILED'].includes(value)

export function validateOutcome(event) {
  const errors = []
  const check = (valid, field, message) => { if (!valid) errors.push({ field, message }) }
  if (!object(event)) return [{ field: 'body', message: 'must be a JSON object' }]
  check(text(event.eventId), 'eventId', 'must be a non-empty string')
  check(['BOOKING_CONFIRMED', 'BOOKING_CANCELLED', 'PAYOUT_UPDATED'].includes(event.eventType), 'eventType', 'must be a supported booking event')
  check(utc(event.occurredAt), 'occurredAt', 'must be a UTC timestamp')
  if (object(event.booking) && event.returnPayout === null) {
    const booking = event.booking
    for (const field of ['bookingId', 'quoteId', 'customerId', 'providerId', 'providerName', 'branchId', 'branchName',
      'branchAddress', 'city', 'propertyTimeZone', 'roomId', 'roomName', 'customerEmail', 'customerPhone',
      'customerCountryOfResidence', 'paymentReference', 'payerOrderId']) {
      check(text(booking[field]), `booking.${field}`, 'must be a non-empty string')
    }
    for (const field of ['discountPolicyId', 'returnPayoutReference', 'failureCause']) {
      check(nullableText(booking[field]), `booking.${field}`, 'must be a string or explicit null')
    }
    check(['US', 'CA'].includes(booking.countryCode), 'booking.countryCode', 'must be US or CA')
    check(typeof booking.bookingId === 'string' && booking.bookingId.startsWith(`${booking.countryCode}-`), 'booking.bookingId', 'must match the property country')
    check(date(booking.checkIn) && date(booking.checkOut) && booking.checkOut > booking.checkIn, 'booking.checkOut', 'must follow checkIn using YYYY-MM-DD dates')
    for (const field of ['roomQuantity', 'adults', 'version']) check(integer(booking[field], 1), `booking.${field}`, 'must be a positive integer')
    check(integer(booking.children), 'booking.children', 'must be a non-negative integer')
    check(booking.roomQuantity <= booking.adults + booking.children, 'booking.roomQuantity', 'must not exceed adults plus children')
    check(['STANDARD', 'PREMIUM'].includes(booking.membershipTier), 'booking.membershipTier', 'must be STANDARD or PREMIUM')
    check(money(booking.totalPaid) && money(booking.discount), 'booking.totalPaid', 'totalPaid and discount must be USD Money objects')
    check(['PENDING_RECEPTIONIST', 'CONFIRMED', 'CANCELLED'].includes(booking.bookingStatus), 'booking.bookingStatus', 'must be a contract booking status')
    check(booking.paymentStatus === 'CAPTURED', 'booking.paymentStatus', 'must be CAPTURED')
    check(booking.cancelledBy === null || ['CUSTOMER', 'RECEPTIONIST'].includes(booking.cancelledBy), 'booking.cancelledBy', 'must be CUSTOMER, RECEPTIONIST or explicit null')
    check(booking.returnPayoutStatus === null || payoutStatus(booking.returnPayoutStatus), 'booking.returnPayoutStatus', 'must be a payout status or explicit null')
    check(utc(booking.createdAt) && utc(booking.updatedAt), 'booking.updatedAt', 'createdAt and updatedAt must be UTC timestamps')
    if (event.eventType === 'BOOKING_CONFIRMED') check(booking.bookingStatus === 'CONFIRMED', 'booking.bookingStatus', 'must be CONFIRMED for this event')
    if (event.eventType === 'BOOKING_CANCELLED') check(booking.bookingStatus === 'CANCELLED', 'booking.bookingStatus', 'must be CANCELLED for this event')
    if (event.eventType === 'PAYOUT_UPDATED') check(payoutStatus(booking.returnPayoutStatus), 'booking.returnPayoutStatus', 'must contain the payout result')
  } else if (event.booking === null && object(event.returnPayout)) {
    const payout = event.returnPayout
    check(event.eventType === 'PAYOUT_UPDATED', 'eventType', 'a payout without a booking must use PAYOUT_UPDATED')
    for (const field of ['returnPayoutReference', 'quoteId', 'paymentReference']) check(text(payout[field]), `returnPayout.${field}`, 'must be a non-empty string')
    check(money(payout.amount), 'returnPayout.amount', 'must be a USD Money object')
    check(payoutStatus(payout.status), 'returnPayout.status', 'must be a payout status')
    check(nullableText(payout.failureCause), 'returnPayout.failureCause', 'must be a string or explicit null')
    check(integer(payout.version, 1), 'returnPayout.version', 'must be a positive integer')
  } else {
    check(false, 'booking', 'provide either booking with returnPayout null, or returnPayout with booking null')
  }
  return errors
}
