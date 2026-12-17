# Değişiklikler

## 2.0.0

Kod baştan yazıldı. 1.0'daki `charms.yml` ve dağıtılmış charm eşyaları aynen çalışır.

### Uyumluluk
- Tek jar 1.16 – 1.21.x arasında çalışır (Java 8 ve üzeri).
- 1.16'da otomatik tamamlamayı ve efekt aramayı, 1.20.5+ sürümlerde menüyü bozabilecek sürüme özel kullanımlar kaldırıldı.
- Türkçe dil ayarlı sunucularda `I/İ` harfi yüzünden bulunamayan efektler düzeltildi.

### Düzeltmeler
- Charm bırakılınca oyuncunun kendi iksiri siliniyordu; artık kalan süresiyle geri geliyor.
- Yenilenme, Zehir ve Solma yanlış hızda çalışıyordu; normal hızına getirildi.
- Gece Görüşü kısa sürelerde titriyordu.
- Can Desteği yenilendikçe ek kalpler eksilebiliyordu.
- Anında Can ve Doygunluk sürekli etki ediyordu; artık ayarlanan sürede bir kez etki ediyor.
- Menüden alınan charm bazen bütün bir yığın olarak geliyordu; artık 1 adet.
- Envanter doluyken alınan charm kayboluyordu; artık yere düşüyor.
- 54'ten fazla charm menüde görünmüyordu; sayfalar eklendi.
- Bozuk `charms.yml` kapanışta boş dosyayla eziliyordu; artık yedekleniyor, yenilemede eski kayıtlar korunuyor.

### Yenilikler
- Zırh yuvaları (`kask`, `göğüs`, `pantolon`, `bot`) ve `iki` (her iki el).
- Yeni komutlar: `bilgi`, `temizle`, `liste`, `ver`, `durum`, `sil`, `yenile`.
- Menüde silme onayı.
- `config.yml` ve `messages.yml`.
- Charm bloklarının yere konulması engellenir (ayarlanabilir).

### Performans
- Yalnızca kullanılan yuvalar kontrol edilir; aktif charm yoksa hiçbir işlem yapılmaz.
- Efekt her saniye değil, süresi azalınca yenilenir. Slot değişimi anında algılanır.
- Dosyaya yazma birleştirilir ve ana iş parçacığı dışında yapılır.
