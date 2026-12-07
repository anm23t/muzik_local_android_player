# WUZZZIK 2.7.1

**English** | [Русский](#wuzzzik-271-на-русском)

A small patch after 2.7: a cleaner look and a lyrics fix. One file: the APK to install (Android 8.0 or newer).

**Better**
- Album ratings sit on colored pills: green for 10.0, light green from 7.0, amber from 5.0, red from 2.0, bright red
  below. The album card also shows the total length: "8 tracks · 1 h 12 min".
- Lyrics no longer use the accent color, so they read on any cover: sung lines light grey, the current one white (the
  word being sung fills with white), the lines to come dark grey.
- The "Sound" dialog shows how far the pitch moves in semitones: Nightcore +3.9, Slowed −3.9, 432 Hz −0.3.
- The cover in the big player is twice as sharp (1024 px instead of 512); lists stay as light as before.
- A new README with screenshots and a table of the gestures that are easy to miss. The repository is now called
  `wuzzzik_muzik_player`; the update check follows it, older versions are redirected by GitHub.

**Fixed**
- A track with LRC lyrics in its tag and a `.ttml` file next to it showed the LRC, in the player and in "Sync lyrics".
  Now the most detailed lyrics win: TTML, then LRC with word times, then LRC by lines, then plain text.

## WUZZZIK 2.7.1 на русском

Небольшой патч после 2.7: вид аккуратнее и исправление текстов. Один файл: APK для установки (Android 8.0 и новее).

**Лучше**
- Оценка альбома на цветной подложке: зелёная для 10.0, светло-зелёная от 7.0, янтарная от 5.0, красная от 2.0,
  ярко-красная ниже. В карточке альбома теперь и общая длительность: «8 треков · 1 ч 12 мин».
- Тексты больше не берут акцентный цвет и читаются на любой обложке: спетые строки светло-серые, текущая белая
  (звучащее слово заливается белым), будущие тёмно-серые.
- В окне «Звук» видно, на сколько полутонов сдвигается тон: Nightcore +3.9, Slowed −3.9, 432 Гц −0.3.
- Обложка в большом плеере вдвое чётче (1024 px вместо 512); списки остались такими же лёгкими.
- Новый README со скриншотами и таблицей жестов, которые легко пропустить. Репозиторий теперь называется
  `wuzzzik_muzik_player`; проверка обновлений идёт по новому адресу, старые версии GitHub перенаправляет сам.

**Исправлено**
- Трек с LRC в теге и файлом `.ttml` рядом показывал LRC, и в плеере, и в «Синхронизации текста». Теперь побеждает
  самый подробный текст: TTML, затем LRC со временем слов, затем LRC по строкам, затем обычный текст.
