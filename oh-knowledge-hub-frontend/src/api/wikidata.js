import request from './request'

export function searchWikidata(keyword) {
  return request.get('/wikidata/search', { params: { q: keyword } })
}

export function getWikidataEntity(qid) {
  return request.get(`/wikidata/entity/${qid}`)
}

export function enhanceDoc(title) {
  return request.get('/wikidata/enhance', { params: { title: title } })
}
