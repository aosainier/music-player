import { watch, onUnmounted } from 'vue'

// 到期或校验失败时请求换图；业务提交期间延后执行。
export function useCaptchaExpiry(blocked, refresh) {
    let timer
    let pending = false
    let disposed = false
    function requestRefresh() {
        if (disposed) return
        pending = true
        if (!blocked()) {
            pending = false
            refresh()
        }
    }
    function renewed() {
        clearTimeout(timer)
        pending = false
        if (!disposed) timer = setTimeout(requestRefresh, 120000)
    }
    watch(blocked, (value) => {
        if (!value && pending) requestRefresh()
    })
    onUnmounted(() => {
        disposed = true
        clearTimeout(timer)
    })
    return { renewed, requestRefresh }
}
