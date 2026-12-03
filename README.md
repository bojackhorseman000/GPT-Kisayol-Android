# GPT Kısayol — Android 1.0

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

Uygulamanın internet izni yoktur; yalnızca bağlantıları başka uygulamalarda açar. Hesap şifresi, oturum çerezi ve API anahtarı toplamaz. Kayıtlar uygulamanın özel SharedPreferences alanındadır; JSON dışa aktarma şifreli değildir.
ChatGPT hesabındaki tüm sohbet ve projeler otomatik listelenmez. ChatGPT Android uygulamasının belirli sohbet/proje URL'sini doğrudan açması Android bağlantı ayarlarına bağlıdır.
Ana ekran kısayolları yalnızca destekleyen launcher'larda çalışır. Yedekten yeniden eklenen kayıtların kimlikleri yenilenir. Boş klasör oluşturma, widget ve cihazlar arası senkronizasyon yoktur.
Kaynak kodu Android SDK olmadan hazırlanmıştır; ilk gerçek Android derlemesi GitHub Actions üzerinden yapılacaktır.
