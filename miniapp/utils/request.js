/**
 * API 基址：
 * - 开发（H5/模拟器）：留空走 vite 代理 /api → localhost:8080
 * - 真机调试：改为电脑局域网 IP，如 http://192.168.1.10:8080
 * - 生产：改为 HTTPS 域名
 */
export const API_BASE = ''

export const TOKEN_KEY = 'aierp_access_token'
export const REFRESH_KEY = 'aierp_refresh_token'
export const USER_KEY = 'aierp_user'

export function getToken() {
  return uni.getStorageSync(TOKEN_KEY) || ''
}

export function setSession(data) {
  uni.setStorageSync(TOKEN_KEY, data.accessToken || '')
  uni.setStorageSync(REFRESH_KEY, data.refreshToken || '')
  if (data.user) uni.setStorageSync(USER_KEY, JSON.stringify(data.user))
}

export function clearSession() {
  uni.removeStorageSync(TOKEN_KEY)
  uni.removeStorageSync(REFRESH_KEY)
  uni.removeStorageSync(USER_KEY)
}

export function getUser() {
  try {
    return JSON.parse(uni.getStorageSync(USER_KEY) || 'null')
  } catch (e) {
    return null
  }
}

/** 统一请求：业务失败（code!==200）resolve 原包；401 跳登录 */
export function request(method, url, data) {
  return new Promise((resolve, reject) => {
    uni.request({
      url: API_BASE + url,
      method,
      data,
      header: {
        'Content-Type': 'application/json',
        Authorization: getToken() ? `Bearer ${getToken()}` : ''
      },
      success(res) {
        if (res.statusCode === 401) {
          clearSession()
          uni.switchTab({ url: '/pages/login/login' })
          reject(new Error('未认证或登录已过期'))
          return
        }
        if (res.statusCode === 403) {
          reject(new Error('无权限访问'))
          return
        }
        resolve(res.data)
      },
      fail(err) {
        reject(err)
      }
    })
  })
}

export const get = (url) => request('GET', url)
export const post = (url, data) => request('POST', url, data)
