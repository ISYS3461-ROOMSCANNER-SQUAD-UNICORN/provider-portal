import { save } from '../../../shared/api/client.js'
import { clearSession, setSession } from '../../../shared/api/session.js'

export const registerAccount = account => save('/accounts/registrations', 'POST', account)
export const activateAccount = activation => save('/accounts/activations', 'POST', activation)
export const resendActivation = target => save('/accounts/activation-resends', 'POST', target)

export async function login(identifier, password) {
  clearSession() // an old token sent along would make the server refuse the login
  const { accessToken, expiresIn } = await save('/auth/login', 'POST', { identifier, password })
  setSession(accessToken, expiresIn)
}
