import request from './request'
import { unwrapResponse } from './response'

const roomPath = (code) => `/rooms/${encodeURIComponent(code)}`

export const createRoom = (session, signal) =>
    request.post('/rooms', null, { _authSession: session, signal }).then(unwrapResponse)

export const joinRoom = (code, session, signal) =>
    request
        .post(`${roomPath(code)}/join`, null, { _authSession: session, signal })
        .then(unwrapResponse)

export const getRoomTicket = (code, session, signal) =>
    request
        .post(`${roomPath(code)}/ticket`, null, { _authSession: session, signal })
        .then(unwrapResponse)
