import request from './request'
import { unwrapResponse } from './response'

export function generateThemePlaylist(payload, session, signal) {
    return request.post('/recommendations/theme', payload, {
        _authSession: session, signal, timeout: 20000
    }).then(unwrapResponse)
}

export function saveThemePlaylist(payload, session, signal) {
    return request.post('/user/theme-playlists', payload, {
        _authSession: session, signal
    }).then(unwrapResponse)
}

export function getThemePlaylists(session, signal) {
    return request.get('/user/theme-playlists', {
        _authSession: session, signal
    }).then(unwrapResponse)
}

export function getThemePlaylist(id, session, signal) {
    return request.get(`/user/theme-playlists/${encodeURIComponent(id)}`, {
        _authSession: session, signal
    }).then(unwrapResponse)
}
