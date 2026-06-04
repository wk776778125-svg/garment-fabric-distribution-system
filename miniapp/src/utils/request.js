const BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8091'

// 统一提取错误提示，页面里 catch 到异常后不用关心错误来自 HTTP、后端业务码还是 uni.request。
export function getErrorMessage(error, fallback = '操作失败') {
  if (!error) return fallback
  if (error.message) return error.message
  if (error.data && error.data.message) return error.data.message
  if (error.errMsg) return error.errMsg
  return fallback
}

export function request(options) {
  return new Promise((resolve, reject) => {
    // 登录成功后 user 会保存在本地缓存；后续接口统一从这里取 token。
    // 后端会根据 Authorization 里的 token 判断角色，而不是再相信前端传 role。
    const user = uni.getStorageSync('user') || {}
    const token = user.token ? String(user.token).trim() : ''
    uni.request({
      url: BASE_URL + options.url,
      method: options.method || 'GET',
      data: options.data || {},
      header: {
        'Content-Type': 'application/json',
        // token 格式必须和后端 AuthTokenService.verifyFromAuthorization 保持一致。
        ...(token ? { Authorization: 'Bearer ' + token } : {}),
        ...options.header,
      },
      success: (res) => {
        // HTTP 2xx 只代表请求成功到达服务器，业务是否成功还要页面判断 res.code。
        if (res.statusCode >= 200 && res.statusCode < 300) {
          resolve(res.data)
        } else {
          reject({
            statusCode: res.statusCode,
            data: res.data,
            message: (res.data && res.data.message) || '请求失败',
          })
        }
      },
      fail: (err) => {
        // 这里一般是后端没启动、端口不通、跨域或网络异常。
        reject({
          ...err,
          message: err.errMsg || '网络请求失败，请检查后端是否启动',
        })
      },
    })
  })
}
