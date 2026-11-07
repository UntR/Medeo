import { createHash } from 'node:crypto'
import { readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('../docs/rules/', import.meta.url))
const kinds = ['cms', 'xpath', 'api']
const entries = new Map()
const defaultConfig = { listAc: 'list', detailAc: 'detail', format: 'json' }

function check(condition, message) {
    if (!condition) throw new Error(message)
}

function isCmsUrl(value) {
    try {
        const url = new URL(value)
        return typeof value === 'string' && /^https?:\/\//i.test(value) &&
            !url.username && !url.password && !value.includes('?') && !value.includes('#')
    } catch {
        return false
    }
}

function hasOnlyKeys(value, keys) {
    return value && typeof value === 'object' && !Array.isArray(value) &&
        Object.keys(value).every(key => keys.includes(key))
}

for (const kind of kinds) {
    for (const filename of readdirSync(join(root, kind)).sort()) {
        if (!filename.endsWith('.json')) continue
        const path = join(root, kind, filename)
        const bytes = readFileSync(path)
        const rule = JSON.parse(bytes.toString('utf8'))
        const { id, name, version, apiLevel, minAppVersion, lastUpdate, deprecated, tags, author } = rule
        check(bytes.length <= 16 * 1024, `Rule exceeds 16 KiB: ${path}`)
        check(rule.schemaVersion === 1 && rule.kind === kind, `Invalid schema or kind: ${path}`)
        check(typeof id === 'string' && /^[A-Za-z0-9_-]{2,32}$/.test(id) &&
            filename === `${id}.json`, `Invalid ID: ${path}`)
        check(!entries.has(id), `Duplicate rule ID: ${id}`)
        check(typeof name === 'string' && name.trim() && typeof version === 'string' && version.trim(),
            `Missing name or version: ${path}`)
        check(Number.isInteger(apiLevel) && apiLevel >= 1 &&
            Number.isInteger(minAppVersion) && minAppVersion >= 0 &&
            Number.isSafeInteger(lastUpdate) && lastUpdate > 0, `Invalid version metadata: ${path}`)
        check(typeof deprecated === 'boolean' && typeof rule.defaultEnabled === 'boolean' &&
            Array.isArray(tags) && tags.every(tag => typeof tag === 'string') &&
            (author === undefined || typeof author === 'string'), `Invalid rule metadata: ${path}`)
        if (kind === 'cms') {
            const cmsKeys = ['schemaVersion', 'id', 'name', 'kind', 'version', 'apiLevel', 'minAppVersion',
                'lastUpdate', 'deprecated', 'tags', 'author', 'defaultEnabled', 'cms', 'request', 'resolver']
            const { cms, resolver, request } = rule
            const format = cms?.format ?? defaultConfig.format
            check(hasOnlyKeys(rule, cmsKeys) && hasOnlyKeys(cms, ['baseUrl', ...Object.keys(defaultConfig)]) &&
                isCmsUrl(cms.baseUrl) && hasOnlyKeys(resolver, ['type']) && resolver.type === 'direct' &&
                (format === 'json' || (format === 'xml' && apiLevel > 1)) &&
                ['listAc', 'detailAc'].every(key => !Object.hasOwn(cms, key) || cms[key] === defaultConfig[key]),
                `Unsupported CMS configuration: ${path}`)
            if (request !== undefined) {
                check(hasOnlyKeys(request, ['userAgent', 'referer', 'headers']) &&
                    (!Object.hasOwn(request, 'userAgent') || request.userAgent === '') &&
                    (!Object.hasOwn(request, 'referer') || request.referer === '') &&
                    (!Object.hasOwn(request, 'headers') || hasOnlyKeys(request.headers, [])),
                    `Unsupported CMS request defaults: ${path}`)
            }
        }
        entries.set(id, {
            id, name, kind, version, apiLevel, minAppVersion, lastUpdate, deprecated, tags, author,
            sha256: createHash('sha256').update(bytes).digest('hex')
        })
    }
}

const builtinIds = readFileSync(join(root, 'builtin.txt'), 'utf8').trim().split(/\r?\n/)
check(new Set(builtinIds).size === builtinIds.length, 'Duplicate bundled rule ID')
for (const id of builtinIds) {
    const entry = entries.get(id)
    check(entry?.kind === 'cms' && !entry.deprecated && entry.apiLevel === 1 &&
        entry.minAppVersion <= 1, `Invalid bundled CMS rule: ${id}`)
}
const rules = [...entries.values()]
check(rules.length > 0 && rules.length <= 128, 'Index must contain 1–128 entries')
const index = {
    schemaVersion: 1,
    updatedAt: Math.max(...rules.map(rule => rule.lastUpdate)),
    rules
}
const json = JSON.stringify(index, null, 2) + '\n'
check(Buffer.byteLength(json) <= 256 * 1024, 'Index exceeds 256 KiB')
const indexPath = join(root, 'index.json')
if (process.argv.includes('--check')) {
    check(readFileSync(indexPath, 'utf8') === json, 'Run node scripts/build-rule-index.mjs to regenerate index.json')
} else {
    writeFileSync(indexPath, json)
}
console.log(`${rules.length} rules, ${builtinIds.length} bundled`)
