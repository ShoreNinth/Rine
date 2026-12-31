const search = document.getElementById('search')
const results = document.getElementById('results')
const topics = document.getElementById('topics')
const index = new XMLHttpRequest()

function showResults() {
  const query = search.value.trim().toLowerCase()
  results.textContent = ''
  topics.hidden = Boolean(query)
  if (!query) return
  if (!index.response) {
    topics.hidden = false
    return
  }
  const list = document.createElement('ul')
  for (const page of Object.values(index.response)) {
    if (!(page.title + page.body).toLowerCase().includes(query)) continue
    const link = document.createElement('a')
    link.href = page.url
    link.textContent = page.title
    const item = document.createElement('li')
    item.appendChild(link)
    list.appendChild(item)
  }
  if (list.children.length) results.appendChild(list)
  else results.textContent = '没有找到相关内容，请换个关键词。'
}

search.addEventListener('input', showResults)
window.addEventListener('pageshow', showResults)
index.open('GET', 'search_plus_index.json')
index.responseType = 'json'
index.onload = showResults
index.send()
