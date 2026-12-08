import axios from 'axios'

const authRequest = axios.create({
  baseURL: '/api/v1',
  timeout: 10000
})

export async function login(username, password) {
  const resp = await authRequest.post('/auth/login', { username, password })
  if (resp.data.code !== 200) {
    throw new Error(resp.data.message || '登录失败')
  }
  return resp.data.data
}

export async function register(username, password) {
  const resp = await authRequest.post('/auth/register', { username, password })
  if (resp.data.code !== 200) {
    throw new Error(resp.data.message || '注册失败')
  }
  return resp.data.data
}
