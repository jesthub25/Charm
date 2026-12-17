// Kullanim: node run.js <minecraft surumu> <paper|purpur> <charm.jar>
// Gercek bir sunucu acar, bot oyuncu baglar ve eklentiyi oyun icinden dener.
'use strict'
const fs = require('fs')
const path = require('path')
const { spawn } = require('child_process')
const { once } = require('events')

const [version, software, jar] = process.argv.slice(2)
const [, minor, patch = 0] = version.split('.').map(Number)
const atLeast = (m, p = 0) => minor > m || (minor === m && patch >= p)
const dir = path.resolve('sunucu')
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms))

async function until (what, check, timeout = 10000) {
  const end = Date.now() + timeout
  let last
  while (Date.now() < end) {
    last = await check()
    if (last) return last
    await sleep(150)
  }
  throw new Error('Zaman asimi: ' + what)
}

function ok (condition, what) {
  if (!condition) throw new Error('BASARISIZ: ' + what)
  console.log('  [ok] ' + what)
}

// --- Sunucu ---

async function download () {
  const headers = { 'User-Agent': 'jesthub25-charm-ci (https://github.com/jesthub25/Charm)' }
  let url
  if (software === 'purpur') {
    url = `https://api.purpurmc.org/v2/purpur/${version}/latest/download`
  } else {
    const res = await fetch(`https://fill.papermc.io/v3/projects/paper/versions/${version}/builds/latest`, { headers })
    if (!res.ok) throw new Error('Paper surumu bulunamadi: HTTP ' + res.status)
    url = (await res.json()).downloads['server:default'].url
  }
  const res = await fetch(url, { headers })
  if (!res.ok) throw new Error('Sunucu indirilemedi: HTTP ' + res.status)
  fs.writeFileSync(path.join(dir, 'server.jar'), Buffer.from(await res.arrayBuffer()))
}

class Server {
  constructor () {
    this.lines = []
  }

  async start () {
    this.lines = []
    const args = ['-Xmx2G', '-Dfile.encoding=UTF-8', '-Dstdout.encoding=UTF-8', '-Dterminal.jline=false', '-Dterminal.ansi=false']
    // Turkce Windows sunucularindaki buyuk/kucuk harf sorununu (I/i) yakalamak icin.
    if (process.env.TR_LOCALE === 'true') args.push('-Duser.language=tr', '-Duser.country=TR')
    args.push('-jar', 'server.jar', 'nogui')
    this.proc = spawn('java', args, { cwd: dir })
    let rest = ''
    const read = data => {
      const parts = (rest + data).split(/\r?\n/)
      rest = parts.pop()
      for (const line of parts) {
        // eslint-disable-next-line no-control-regex
        const clean = line.replace(/\u001b\[[0-9;]*m/g, '').replace(/§./g, '')
        this.lines.push(clean)
        if (process.env.VERBOSE === 'true') console.log('    | ' + clean)
      }
    }
    this.proc.stdout.setEncoding('utf8').on('data', read)
    this.proc.stderr.setEncoding('utf8').on('data', read)
    await until('sunucu acilisi', () => {
      if (this.proc.exitCode !== null) throw new Error('Sunucu kapandi, kod ' + this.proc.exitCode)
      return this.lines.some(l => /Done \(/.test(l))
    }, 360000)
  }

  send (command) {
    this.proc.stdin.write(command + '\n')
  }

  /** Komutu gonderir ve desene uyan ilk cevap satirini bekler. */
  async ask (command, pattern) {
    const from = this.lines.length
    this.send(command)
    return until(`"${command}" cevabi`, () => {
      for (const line of this.lines.slice(from)) {
        const match = line.match(pattern)
        if (match) return match
      }
    })
  }

  async stop () {
    const closed = once(this.proc, 'exit')
    this.send('stop')
    await closed
  }

  checkLog () {
    const bad = this.lines.filter(l => /org\.jestron|Could not pass event|unhandled exception|generated an exception|Could not load 'plugins|Error occurred while (en|dis)abling Charm/i.test(l) && !/org\.jestron:Charm/.test(l))
    if (bad.length) throw new Error('Konsolda hata var:\n' + bad.join('\n'))
    ok(true, 'konsolda eklenti hatasi yok')
  }
}

// --- Oyuncu verisi ---

const IDS = { 1: 'speed', 5: 'strength', 6: 'instant_health', 10: 'regeneration', 16: 'night_vision', 21: 'health_boost', 22: 'absorption' }

function parseSnbt (text) {
  return JSON.parse(text
    .replace(/([{,]\s*)([A-Za-z_]+)\s*:/g, '$1"$2":')
    .replace(/(-?\d+(?:\.\d+)?)[bslfdBSLFD](?=[,}\]\s])/g, '$1'))
}

class Player {
  constructor (server) {
    this.server = server
  }

  async effects () {
    const tag = atLeast(20, 2) ? 'active_effects' : 'ActiveEffects'
    const match = await this.server.ask(`data get entity Bot ${tag}`, /following entity data: (\[.*\])\s*$|Found no elements/)
    const out = {}
    if (!match[1]) return out
    for (const raw of parseSnbt(match[1])) {
      const e = Object.fromEntries(Object.entries(raw).map(([k, v]) => [k.toLowerCase(), v]))
      const key = typeof e.id === 'number' ? (IDS[e.id] || String(e.id)) : e.id.replace('minecraft:', '')
      out[key] = { amplifier: (e.amplifier || 0), duration: e.duration || 0 }
    }
    return out
  }

  async number (tag) {
    return Number((await this.server.ask(`data get entity Bot ${tag}`, /following entity data: (-?[\d.]+)/))[1])
  }

  waitEffect (key, level, timeout) {
    return until(`${key} ${level}`, async () => {
      const e = (await this.effects())[key]
      return e && e.amplifier === level - 1 && e
    }, timeout)
  }

  waitNoEffect (key, timeout) {
    return until(`${key} kalkmasi`, async () => !(await this.effects())[key], timeout)
  }

  /** slot: hotbar.0, armor.head ... */
  setItem (slot, item) {
    this.server.send(atLeast(17) ? `item replace entity Bot ${slot} with ${item}` : `replaceitem entity Bot ${slot} ${item}`)
  }
}

const LEGACY_CHARMS = `charms:
  charm_eski0001:
    item:
      ==: org.bukkit.inventory.ItemStack
      v: 2567
      type: DIAMOND
      amount: 64
      meta:
        ==: ItemMeta
        meta-type: UNSPECIFIC
        display-name: '{"text":"Eski Charm"}'
        PublicBukkitValues:
          charm:charm_id: charm_eski0001
    active: true
    effects:
    - INCREASE_DAMAGE:60:1:HAND
    - BOYLE_BIR_EFEKT_YOK:60:1:HAND
`

async function main () {
  fs.rmSync(dir, { recursive: true, force: true })
  fs.mkdirSync(path.join(dir, 'plugins', 'Charm'), { recursive: true })
  await download()
  fs.copyFileSync(jar, path.join(dir, 'plugins', 'Charm.jar'))
  fs.writeFileSync(path.join(dir, 'plugins', 'Charm', 'charms.yml'), LEGACY_CHARMS)
  fs.writeFileSync(path.join(dir, 'eula.txt'), 'eula=true\n')
  fs.writeFileSync(path.join(dir, 'server.properties'), [
    'online-mode=false', 'server-port=25565', 'level-type=flat', 'spawn-protection=0', 'view-distance=4',
    'allow-nether=false', 'spawn-monsters=false', 'spawn-animals=false', 'difficulty=peaceful', 'sync-chunk-writes=false',
    'enforce-secure-profile=false', 'max-tick-time=-1', 'gamemode=survival'
  ].join('\n') + '\n')
  fs.writeFileSync(path.join(dir, 'bukkit.yml'), 'settings:\n  allow-end: false\n  connection-throttle: -1\n')

  const server = new Server()
  let bot
  try {
    console.log(`== ${software} ${version}: sunucu aciliyor`)
    await server.start()
    ok(server.lines.some(l => /Charm etkin: 1 charm/.test(l)), 'eklenti acildi, 1.0 kaydi okundu')
    ok(fs.readdirSync(path.join(dir, 'plugins', 'Charm')).some(f => f.startsWith('charms-yedek-')), 'gecersiz satir icin yedek alindi')

    bot = require('mineflayer').createBot({ host: '127.0.0.1', port: 25565, username: 'Bot', auth: 'offline', version })
    bot.on('error', e => console.log('    bot hatasi: ' + e.message))
    bot.on('kicked', r => console.log('    bot atildi: ' + JSON.stringify(r)))
    await Promise.race([once(bot, 'spawn'), sleep(60000).then(() => { throw new Error('bot baglanamadi') })])
    const player = new Player(server)
    server.send('op Bot')
    server.send(`gamerule ${atLeast(21, 11) ? 'minecraft:natural_health_regeneration' : 'naturalRegeneration'} false`)
    await sleep(1500)
    const hold = slot => bot.setQuickBarSlot(slot)
    const chat = async text => { bot.chat(text); await sleep(700) }
    const list = async id => server.ask('charm liste', new RegExp(id + '.*\\| (AKT|PAS)')).then(m => m[1])

    console.log('== 1.0 uyumlulugu ve elde tutma')
    hold(8)
    await server.ask('charm ver Bot charm_eski0001 1', /verildi/)
    hold(0)
    const first = await player.waitEffect('strength', 2)
    ok(first.duration <= 60, 'eski charm calisiyor (Guc II, en fazla 3 sn)')
    for (let i = 0; i < 25; i++) {
      const e = (await player.effects()).strength
      if (!e || e.amplifier !== 1) throw new Error('BASARISIZ: elde tutarken efekt kesildi')
      await sleep(200)
    }
    ok(true, 'elde tutulurken efekt hic kesilmedi')
    hold(8)
    await player.waitNoEffect('strength', 900)
    ok(true, 'slot degisince efekt hemen kalkti')

    console.log('== Yabanci efektler korunuyor')
    server.send('effect give Bot minecraft:strength 600 0')
    await player.waitEffect('strength', 1)
    hold(0)
    await player.waitEffect('strength', 2)
    hold(8)
    ok((await player.waitEffect('strength', 1)).duration > 11000, 'charm oncesi iksir kalan suresiyle geri geldi')
    // Farkli bekleme sureleri: iksirden sonra charm hic / bir kez / birkac kez yenilenmisken.
    for (const wait of [100, 800, 1600, 2400, 5000]) {
      server.send('effect clear Bot')
      await player.waitNoEffect('strength')
      hold(0)
      await player.waitEffect('strength', 2)
      server.send('effect give Bot minecraft:strength 600 0')
      await sleep(wait)
      if ((await player.effects()).strength.amplifier !== 1) throw new Error('BASARISIZ: zayif iksir charmi bozdu')
      hold(8)
      ok((await player.waitEffect('strength', 1, 900)).duration > 11000, `charm eldeyken icilen iksir geri geldi (${wait} ms)`)
    }
    server.send('effect give Bot minecraft:strength 600 4')
    await player.waitEffect('strength', 5)
    hold(0)
    await sleep(1500)
    ok((await player.effects()).strength.amplifier === 4, 'daha guclu yabanci efekte dokunulmadi')
    server.send('effect clear Bot')
    await player.waitEffect('strength', 2, 3000)
    ok(true, 'efekt silinince charm yeniden verdi')
    hold(8)
    await player.waitNoEffect('strength')

    console.log('== Komutlar')
    player.setItem('hotbar.1', 'diamond_sword')
    await sleep(500)
    hold(1)
    await chat('/charm ekle speed 5s sağ 2')
    await player.waitEffect('speed', 2)
    ok(true, '/charm ekle')
    await chat('/charm add minecraft:invisibility 5s both')
    await until('gorunmezlik', async () => Object.keys(await player.effects()).some(k => k === 'invisibility' || k === '14'))
    ok(true, '/charm add, iki el ve tam ad')
    await chat('/charm remove invisibility_right')
    await until('gorunmezlik kalkmasi', async () => !Object.keys(await player.effects()).some(k => k === 'invisibility' || k === '14'))
    ok(true, '/charm remove (1.0 bicimi)')
    const swordId = (await server.ask('charm liste', /(charm_[0-9a-f]{8}) diamond_sword/))[1]
    await server.ask(`charm durum ${swordId}`, /PAS/)
    await player.waitNoEffect('speed')
    await server.ask(`charm toggle ${swordId}`, /AKT/)
    await player.waitEffect('speed', 2)
    ok(true, 'aktif/pasif aninda etkili')
    const completions = await bot.tabComplete('/charm ekle st').catch(() => null)
    if (completions) ok(completions.some(c => (c.match || c) === 'strength'), 'otomatik tamamlama')
    for (const bad of ['/charm ekle yok 5s sag', '/charm ekle speed abc sag', '/charm ekle speed 5s burun', '/charm ekle speed 5s sag 999', '/charm ekle', '/charm ver', '/charm sil yok']) await chat(bad)
    await server.ask('charm ekle speed 5s sag', /oyun i/)
    await chat('/charm bilgi')
    ok(true, 'hatali girisler sorunsuz reddedildi')

    console.log('== Ozel efektler')
    player.setItem('hotbar.2', 'stick')
    await sleep(500)
    hold(2)
    await chat('/charm ekle health_boost 3s sag 2')
    await player.waitEffect('health_boost', 2)
    server.send('effect give Bot minecraft:instant_health 1 5')
    await until('can dolmasi', async () => (await player.number('Health')) >= 28)
    await sleep(6000)
    ok((await player.number('Health')) >= 28, 'Can Destegi yenilenirken kalpler eksilmedi')
    hold(8)
    await player.waitNoEffect('health_boost')

    player.setItem('hotbar.3', 'apple')
    await sleep(500)
    hold(3)
    await chat('/charm ekle instant_health 10s sag 1')
    server.send('effect give Bot minecraft:instant_damage 1 1')
    await until('hasar', async () => (await player.number('Health')) <= 12)
    const hurt = await player.number('Health')
    for (let i = 0; i < 6; i++) { hold(i % 2 ? 3 : 8); await sleep(200) }
    ok((await player.number('Health')) === hurt, 'Aninda Can slot degistirerek somurulemiyor')
    await until('aninda can', async () => (await player.number('Health')) === hurt + 4, 12000)
    ok(true, 'Aninda Can ayarlanan aralikta bir kez etki ediyor')
    hold(8)

    player.setItem('hotbar.4', 'iron_helmet')
    await sleep(500)
    hold(4)
    await chat('/charm ekle night_vision 3s kask')
    ok(!(await player.effects()).night_vision, 'kask charmi eldeyken etki etmiyor')
    await until('kaski bulma', () => bot.heldItem && bot.heldItem.name === 'iron_helmet')
    await bot.equip(bot.heldItem, 'head')
    await player.waitEffect('night_vision', 1)
    for (let i = 0; i < 20; i++) {
      const e = (await player.effects()).night_vision
      if (!e || e.duration <= 200) throw new Error('BASARISIZ: gece gorusu titreme sinirina indi')
      await sleep(250)
    }
    ok(true, 'kask charmi calisiyor, gece gorusu titremiyor')

    console.log('== Yere koyma')
    player.setItem('hotbar.5', 'stone')
    await sleep(500)
    hold(5)
    await chat('/charm ekle speed 5s sag')
    const floor = bot.blockAt(bot.entity.position.offset(1, -1, 0).floored())
    await bot.lookAt(floor.position.offset(0.5, 1, 0.5), true)
    await bot.placeBlock(floor, { x: 0, y: 1, z: 0, scaled: () => ({ x: 0, y: 0.5, z: 0 }), plus: p => floor.position.offset(0, 1, 0), minus: p => floor.position.offset(0, -1, 0) }).catch(() => {})
    await sleep(500)
    const at = floor.position.offset(0, 1, 0)
    const placed = await server.ask(`execute if block ${at.x} ${at.y} ${at.z} minecraft:stone`, /Test (passed|failed)/)
    ok(placed[1] === 'failed', 'charm blok yere konulamadi')

    console.log('== Menu')
    hold(8)
    const opened = once(bot, 'windowOpen')
    bot.chat('/charm menu')
    const [window] = await Promise.race([opened, sleep(10000).then(() => { throw new Error('menu acilmadi') })])
    await sleep(700)
    const click = async (slot, button, mode) => { await Promise.race([bot.clickWindow(slot, button, mode).catch(() => {}), sleep(1000)]); await sleep(600) }
    const find = name => window.slots.findIndex((s, i) => i < 45 && s && s.name === name)
    ok(find('diamond') === 0 && find('diamond_sword') > 0, 'menude charmlar listeleniyor')
    const diamonds = () => server.ask('clear Bot minecraft:diamond 0', /(\d+) (?:matching )?item|No items/).then(m => Number(m[1] || 0))
    const before = await diamonds()
    await click(0, 0, 0)
    ok(await diamonds() === before + 1, 'sol tik 1 adet verdi')
    await click(0, 1, 0)
    ok(await list('charm_eski0001') === 'PAS', 'sag tik pasif yapti')
    await click(0, 1, 0)
    ok(await list('charm_eski0001') === 'AKT', 'sag tik yeniden aktif yapti')
    for (const [slot, button, mode] of [[0, 0, 4], [0, 1, 4], [0, 8, 2], [0, 0, 6], [54, 0, 1], [81, 0, 1]]) await click(slot, button, mode)
    ok(await diamonds() === before + 1, 'Q, sayi tusu, cift tik ve shift ile esya calinamadi')
    await click(0, 0, 1)
    await list('charm_eski0001')
    await click(33, 0, 0)
    await list('charm_eski0001')
    ok(true, 'silme onayindan vazgecilebiliyor')
    await click(0, 0, 1)
    await click(29, 0, 0)
    await server.ask('charm durum charm_eski0001', /bulunamad/)
    ok(true, 'onaylaninca silindi')
    bot.closeWindow(window)
    hold(0)
    await sleep(1500)
    ok(!(await player.effects()).strength, 'silinen charmin kopyasi etkisiz')

    console.log('== Kayit ve yeniden yukleme')
    const count = (await server.ask('charm yenile', /\((\d+) charm\)/))[1]
    ok(count === '5', '/charm yenile (5 charm)')
    const file = path.join(dir, 'plugins', 'Charm', 'charms.yml')
    ok(/speed:100:1:HAND/.test(fs.readFileSync(file, 'utf8')), 'charms.yml diske yazildi')
    const good = fs.readFileSync(file)
    fs.writeFileSync(file, 'charms: [bozuk\n  : {')
    await server.ask('charm yenile', /okunamad.*korunuyor/)
    ok((await server.ask('charm liste', /(charm_[0-9a-f]{8}) diamond_sword/))[1] === swordId, 'bozuk dosyada kayitlar korundu')
    fs.writeFileSync(file, good)

    hold(1)
    await player.waitEffect('speed', 2)
    await server.ask(`charm durum ${swordId}`, /PAS/) // Kapanirken bekleyen kayit
    bot.quit()
    bot = null
    await server.stop()
    server.checkLog()
    await server.start()
    ok(server.lines.some(l => /Charm etkin: 5 charm/.test(l)), 'yeniden acilista 5 charm okundu')
    ok(await list(swordId) === 'PAS', 'kapanirken bekleyen degisiklik kaydedildi')
    await server.stop()
    server.checkLog()
    console.log(`== ${software} ${version}: TUM TESTLER GECTI`)
    process.exit(0)
  } catch (error) {
    console.log('\n' + (error.stack || error))
    console.log('\n--- Sunucu konsolu (son 80 satir) ---\n' + server.lines.slice(-80).join('\n'))
    if (bot) bot.end()
    if (server.proc) server.proc.kill('SIGKILL')
    process.exit(1)
  }
}

main().catch(error => { console.error(error); process.exit(1) })
