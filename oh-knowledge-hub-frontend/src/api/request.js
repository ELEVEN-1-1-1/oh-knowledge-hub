import axios from 'axios'
import { message } from 'ant-design-vue'

const request = axios.create({
  baseURL: '/api/v1',
  timeout: 30000
})

// 请求拦截器：自动注入 token + workspaceId
request.interceptors.request.use(config => {
  const token = localStorage.getItem('token')
  if (token) {
    config.headers['Authorization'] = 'Bearer ' + token
  }
  return config
})

// 响应拦截器
request.interceptors.response.use(
  resp => resp.data,
  error => {
    if (error.response?.status === 401) {
      localStorage.removeItem('token')
      localStorage.removeItem('userId')
      window.location.hash = '#/login'
      return Promise.reject(error)
    }
    const msg = error.response?.data?.message || error.message
    message.error(msg)
    return Promise.reject(error)
  }
)

export default request
