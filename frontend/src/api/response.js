/** 业务失败转为异常，避免页面误显示空数据。 */
export function unwrapResponse(response) {
    if (!response.data?.success) throw new Error(response.data?.message || '加载失败，请稍后重试')
    return response.data.data
}
