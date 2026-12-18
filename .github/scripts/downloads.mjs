import { readFileSync, writeFileSync } from 'node:fs'

const { VERSION: version, TAG: tag, GITHUB_REPOSITORY: repo } = process.env
const assets = new Set(JSON.parse(readFileSync('assets.json', 'utf8')).map(a => a.name))
const base = 'https://github.com/' + repo + '/releases/download/' + tag + '/'
function edition(id, name, file) {
  if (!assets.has(file)) throw new Error('Missing release asset ' + file)
  return { id, name, raw_url: base + file }
}

// Keep this in sync with upload-release-assets.sh and the package matrix.
const platforms = ['windows', 'linux'].map(os => {
  const windows = os === 'windows'
  const title = windows ? 'Windows' : 'Linux'
  const prefix = 'Veyra-Client_' + version + '_' + os + '_x86_64.'
  const editions = windows
    ? [edition('gui', 'App (installer)', prefix + 'exe')]
    : [edition('appimage', 'AppImage', prefix + 'AppImage'), edition('deb', 'Debian package', prefix + 'deb')]
  editions.push(edition('cli', 'CLI', 'veyra-cli-' + os + '-x86_64' + (windows ? '.exe' : '')))
  return {
    id: os + '-x64', name: title + ' (x64)', os: title, arch: 'x86', bitness: '64',
    methods: [{ id: 'direct', name: 'Direct download', type: 'direct', editions }]
  }
})
const downloads = { version, pub_date: new Date().toISOString(), platforms }
writeFileSync('downloads.json', JSON.stringify(downloads, null, 2) + '\n')
