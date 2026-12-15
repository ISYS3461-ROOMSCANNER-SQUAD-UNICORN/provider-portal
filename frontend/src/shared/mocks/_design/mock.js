// Mock helpers shared by every page. Mock-only: the React app replaces all of this.
// 1. Fills <aside class="side" data-active="bookings"> with the sidebar.
// 2. Builds the state switcher from <div class="states" data-states="Ready:ready,Empty:empty">
//    and shows only elements whose data-state lists the picked state. ?state=empty preselects one.
// 3. data-open="dialogId" opens a <dialog>, data-close closes the nearest one.
// 4. <div class="toast" data-delay="1500" hidden> appears after the delay, hides 5 s later,
//    and only in the states its own data-state lists (if any).
// 5. A `.tabs a` whose href has ?state=X is marked selected while state X is shown.

const NAV = [
  { group: 'Front desk', items: [
    { key: 'bookings', label: 'Bookings', icon: 'calendar-check', href: '../S4-Booking/bookings.html', count: 3 },
    { key: 'ratings', label: 'Ratings', icon: 'star', href: '../S3-Ratings/ratings.html' },
  ] },
  { group: 'Hotel', items: [
    { key: 'properties', label: 'Properties', icon: 'building-2', href: '../S2-Property/branches.html' },
    { key: 'discounts', label: 'Discounts', icon: 'badge-percent', href: '../S2-Property/discounts.html' },
  ] },
  { group: 'Account', items: [
    { key: 'profile', label: 'Profile', icon: 'user-round', href: '../S1-Accounts/profile.html' },
    { key: 'subscription', label: 'Subscription', icon: 'gem', href: '../S1-Accounts/subscription.html' },
  ] },
]

function renderSide(side) {
  const active = side.dataset.active
  const link = (n) => `<a href="${n.href}" class="${n.key === active ? 'on' : ''}" ${n.key === active ? 'aria-current="page"' : ''}>
      <i data-lucide="${n.icon}"></i>${n.label}${n.count ? `<span class="count" aria-label="${n.count} waiting">${n.count}</span>` : ''}</a>`
  const groups = NAV.map((g) => `<div class="nav-group"><h2>${g.group}</h2>${g.items.map(link).join('')}</div>`).join('')
  side.innerHTML = `
    <div class="brand"><span class="logo"><i data-lucide="bed-double"></i></span>
      <div>RoomScanner<small>Provider Portal</small></div></div>
    <nav class="nav" aria-label="Main">${groups}</nav>
    <div class="side-foot"><span class="avatar">HM</span>
      <div><strong>Harbor Mist Hotel</strong>Receptionist</div>
      <a href="../S1-Accounts/login.html" aria-label="Log out"><i data-lucide="log-out"></i></a></div>`
}

function initStates(bar) {
  document.body.append(bar) // float it over the page; a blurred top bar would trap a fixed child
  const options = bar.dataset.states.split(',').map((s) => s.split(':'))
  const wanted = new URLSearchParams(location.search).get('state')
  const show = (state) => {
    document.body.dataset.current = state
    document.querySelectorAll('[data-state]:not(.toast)').forEach((el) => {
      el.hidden = !el.dataset.state.split(' ').includes(state)
    })
    document.querySelectorAll('.toast[data-state]').forEach((t) => { t.hidden = true })
    bar.querySelectorAll('button').forEach((b) => b.classList.toggle('on', b.value === state))
    document.querySelectorAll('.tabs a[href*="state="]').forEach((a) => {
      const on = new URL(a.href).searchParams.get('state') === state
      a.classList.toggle('on', on)
      if (on) a.setAttribute('aria-current', 'page')
      else a.removeAttribute('aria-current')
    })
  }
  bar.innerHTML = '<span>Mock state</span>' + options.map(([label, value]) => `<button type="button" value="${value}">${label}</button>`).join('')
  bar.addEventListener('click', (e) => e.target.value && show(e.target.value))
  show(options.some(([, v]) => v === wanted) ? wanted : options[0][1])
}

document.querySelectorAll('aside.side[data-active]').forEach(renderSide)
document.querySelectorAll('.states[data-states]').forEach(initStates)

document.addEventListener('click', (e) => {
  const opener = e.target.closest('[data-open]')
  if (opener) document.getElementById(opener.dataset.open)?.showModal()
  const closer = e.target.closest('[data-close]')
  if (closer) closer.closest('dialog')?.close()
})

document.querySelectorAll('.toast[data-delay]').forEach((t) => {
  setTimeout(() => {
    const allowed = !t.dataset.state || t.dataset.state.split(' ').includes(document.body.dataset.current)
    if (!allowed) return
    t.hidden = false
    setTimeout(() => { t.hidden = true }, 5000)
  }, Number(t.dataset.delay))
})

window.lucide?.createIcons()
