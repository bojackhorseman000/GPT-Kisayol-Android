# GPT Kısayol — Android 1.2

ChatGPT projelerini, sohbetlerini ve kişisel klasörlerini tek dokunuşla açmak için bağımsız, yerel Android uygulaması. OpenAI'nin resmî bir uygulaması değildir.

## Özellikler

- Proje ve sohbet kayıtları: ekleme, düzenleme, silme, bağlantı kopyalama.
- Klasör ve alt klasör gezinmesi (Tıp/Dahiliye/Kardiyoloji gibi).
- Favoriler, son açılanlar, tür filtreleri ve Türkçe arama.
- Android 8+ destekleyen başlatıcılarda kayıt veya klasör için ayrı ana ekran simgesi.
- Android paylaş menüsünden bağlantı alma.
- ChatGPT uygulaması öncelikli açma; desteklenmiyorsa Android'in varsayılan bağlantı yönlendirmesi.
- Sistem açık/koyu teması, yerel kayıt, JSON dışa aktarma ve birleştirerek içe aktarma.

## APK oluşturma

GitHub > Actions > Android APK > Run workflow. main veya master dalına push da derlemeyi tetikler.
Başarılı çalışmanın Artifacts bölümünden GPT-Kisayol-Android paketini indir. ZIP'i açıp app-debug.apk dosyasını kur.

APK debug imzalıdır; Play Store yayını için değildir. GitHub'ın geçici debug anahtarı farklı derlemelerde değişebilir; güncelleme sırasında yeniden kurulum gerekebilir. Önce JSON yedeği al.

## Yerel derleme

JDK 17, Android SDK 35, AGP 8.7.3 ve Gradle 8.9 gerekir. Gradle Wrapper JAR dahil değildir.
Gradle 8.9 kurulu ve ANDROID_HOME tanımlıyken:
- gradle :app:assembleDebug :app:lintDebug
- bash tests/run.sh

## Kullanım

Tarayıcıda ilgili proje veya sohbeti aç ve normal adres çubuğu bağlantısını kopyala. Paylaşılmış bağlantı oluşturmak gerekmez. GPT Kısayol > + Ekle > bağlantıyı yapıştır, başlık ve tür seç, istersen klasör yolunu ve simgesini gir.
Aç düğmesi kaydı açar; Sabitle düğmesi Android ana ekran onayı ister. Klasörler sekmesinden klasörler de sabitlenebilir.

## Gizlilik ve sınırlamalar

Uygulama, isteğe bağlı şifreli senkronizasyon için internet izni kullanır. Hesap şifresi, oturum çerezi ve API anahtarı toplamaz. Kayıtlar uygulamanın özel SharedPreferences alanındadır; JSON dışa aktarma şifreli değildir.
ChatGPT hesabındaki tüm sohbet ve projeler otomatik listelenmez. ChatGPT Android uygulamasının belirli sohbet/proje URL'sini doğrudan açması Android bağlantı ayarlarına bağlıdır.
Ana ekran kısayolları yalnızca destekleyen launcher'larda çalışır. Yedekten yeniden eklenen kayıtların kimlikleri yenilenir. Boş klasör oluşturma henüz yoktur.
Kaynak kodu Android SDK olmadan hazırlanmıştır; ilk gerçek Android derlemesi GitHub Actions üzerinden yapılacaktır.

## Telefon / tablet senkronizasyonu (1.1)

1. GitHub'da ayrı bir **Private** depo oluştur ve README ile başlat. Uygulamanın herkese açık kaynak kodu deposunu kullanma.
2. https://github.com/settings/personal-access-tokens/new adresinden fine-grained PAT oluştur; Repository access: yalnızca bu gizli depo; Repository permissions > Contents: Read and write. Token'ı kimseye gönderme.
3. İki cihazda GPT Kısayol > Yedek / Ayarlar > Cihazlar arası senkronizasyon. Aynı depo ve güçlü kasa parolası; cihaz başına ayrı token kullanılabilir.
4. Bağlan. Uygulama açıkken yaklaşık 30 saniyede bir, açılışta ve yerel değişikliklerden sonra senkronize olur. İstersen "Şimdi senkronize et" kullan.

Şifreli kasa AES-256-GCM, rastgele IV/tuz ve PBKDF2-HMAC-SHA256 (210.000 iterasyon) kullanır. Yerel erişim bilgileri Android Keystore ile şifrelenir. Uzak depo gizli değilse işlem reddedilir. Kayıtlar sabit kimlikle birleştirilir; aynı kayıttaki eşzamanlı değişiklikler son mantıksal zaman damgasıyla çözülür. Silmeler tombstone olarak tutulur. GitHub içerik SHA kontrolü eşzamanlı yazmalarda yeniden deneme sağlar. GitHub sürüm geçmişinde şifreli eski sürümler kalabilir. Parola unutulursa buluttaki kasa kurtarılamaz. Kasa boyutu yaklaşık 700 KB ile sınırlıdır. Yerel kayıtlar internetsiz kullanılabilir. Android ana ekran simgeleri her cihazda ayrıca sabitlenir. Arka planda sürekli senkronizasyon yapılmaz. Cihazlar arası gerçek uçtan uca test henüz yapılmadı.

Güncellemeden önce JSON yedeği al; debug APK imzası değişmişse eski sürümü kaldırıp yeni sürümü kurman gerekebilir. Silme işleminden önce yedeğini doğrula.

## Ana ekran widget'ı (1.2)

Android ana ekranına uzun bas > Widget'lar > GPT Kısayol – Hızlı erişim. Favoriler, son açılanlar, tüm kayıtlar veya belirli klasör ve alt klasörlerini seç. Her widget bağımsız ayarlanır. Sağ üstteki dişli ile görünüm değiştirilebilir; widget yeniden boyutlandırılabilir. Başlığa dokunarak ilgili uygulama görünümü, satıra dokunarak sohbet/proje açılır. Widget en fazla 10 kayıt gösterir; kalanları başlığa dokunarak aç. Kayıt değişiklikleri ve başarılı senkronizasyon sonrası widget güncellenir. Widget kendi başına arka plan bulut senkronizasyonu başlatmaz. Widget ayarları ve ana ekran yerleşimleri cihaz bazındadır. Fiziksel cihaz ve launcher testleri henüz yapılmadı.
