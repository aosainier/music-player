import { AUTH_CODES } from '../constants/authCodes'

export function shouldShowCaptcha(result) {
    return [AUTH_CODES.CAPTCHA_REQUIRED, AUTH_CODES.CAPTCHA_INVALID].includes(result?.code)
}
// 是否刷新已显示的图片；首次展示由组件负责获取图片。
export function shouldRefreshCaptcha(result) {
    return shouldShowCaptcha(result) || isPasswordInvalid(result) || isSmsCodeInvalid(result)
}
export function isPasswordInvalid(result) {
    return result?.code === AUTH_CODES.PASSWORD_INVALID
}
export function isSmsCodeInvalid(result) {
    return [AUTH_CODES.SMS_INVALID, AUTH_CODES.SMS_EXPIRED].includes(result?.code)
}
