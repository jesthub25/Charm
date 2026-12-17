# Charm

Elde tutulan veya giyilen özel eşyalarla oyunculara efekt veren Minecraft sunucu eklentisi.

- **Sürümler:** 1.16 – 1.21.x, tek jar (Paper, Purpur, Spigot)
- **Java:** Sunucunun kullandığı sürüm yeterli (Java 8+)
- **Bağımlılık:** Yok

## Kurulum

1. [Releases](https://github.com/jesthub25/Charm/releases/latest) sayfasından `Charm-x.y.z.jar` dosyasını indir.
2. Eski Charm jar'ını sil, yenisini `plugins` klasörüne koy.
3. Sunucuyu yeniden başlat.

1.0'dan geçişte `charms.yml` ve oyunculardaki charm eşyaları aynen çalışır.

## Komutlar

Hepsi `charm.admin` izni ister. `/efekt` kısa addır, İngilizce adlar da çalışır.

| Komut | İngilizce | Açıklama |
|---|---|---|
| `/charm ekle <efekt> <süre> <yer> [seviye]` | `add` | Eldeki eşyaya efekt ekler |
| `/charm kaldir <efekt> [yer]` | `remove` | Eldeki eşyadan efekt kaldırır |
| `/charm bilgi` | `info` | Eldeki charmı gösterir |
| `/charm temizle` | `clear` | Eldeki eşyayı normal eşyaya çevirir |
| `/charm menu` | `gui` | Yönetim menüsü |
| `/charm liste [sayfa]` | `list` | Tüm charmlar |
| `/charm ver <oyuncu> <id> [miktar]` | `give` | Charm verir (konsoldan da çalışır) |
| `/charm durum <id>` | `toggle` | Aktif/pasif yapar |
| `/charm sil <id>` | `delete` | Kalıcı olarak siler |
| `/charm yenile` | `reload` | Dosyaları yeniden yükler |

- **Süre:** `3s`, `2m`, `1h` (en fazla 24 saat)
- **Yer:** `sağ`, `sol`, `iki`, `kask`, `göğüs`, `pantolon`, `bot`
- **Örnek:** `/charm ekle strength 5s sağ 2`

Aynı charmın kopyaları tek kaydı paylaşır: birine eklenen efekt hepsinde geçerli olur.

## Sürenin anlamı

- **Normal efektler:** Eşya taşındığı sürece efekt kesilmeden yenilenir. `birakinca-kaldir: false` yapılırsa eşya bırakıldıktan sonra bu süre kadar daha devam eder.
- **Anında Can, Anında Hasar, Doygunluk:** Bu süre kaç saniyeyse o kadar saniyede bir kez etki eder.
- **Sönümleme:** Ek kalpler bu süreye göre yeniden dolar.

## İzinler

| İzin | Varsayılan | Açıklama |
|---|---|---|
| `charm.admin` | op | Komutlar ve menü |
| `charm.use` | herkes | Efekt alma (yalnızca `izin-gerekli: true` ise denetlenir) |

## Dosyalar

- `config.yml`: kontrol aralığı, kapalı dünyalar, parçacık/simge, izin, en yüksek seviye
- `messages.yml`: tüm mesajlar, menü metinleri ve efekt adları (`&` ve `&#RRGGBB`)
- `charms.yml`: charm kayıtları

## Derleme

```
mvn clean package
```

Her gönderimde GitHub Actions, eklentiyi 1.16.1'den 1.21.11'e kadar gerçek sunucularda bir bot oyuncuyla dener (`e2e/run.js`).

### Yeni sürüm yayınlama

1. `pom.xml` sürümünü yükselt, `CHANGELOG.md` dosyasına aynı numarayla başlık ekle.
2. **Actions → Release yayınla → Run workflow**.

Geliştirici: Jestron
