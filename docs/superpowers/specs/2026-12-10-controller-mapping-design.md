# Set butang controller (design ringkas, diluluskan 2026-12-10)

## Kenapa
Controller lain langsung tak boleh guna dalam game. Punca dalam kod: app hanya terima kod butang
gamepad standard (`Controllers.retroKey`); kod lain (`BUTTON_1..16`, kekunci keyboard, stick pada
paksi luar biasa) dibuang. Pengguna nak set butang mana-mana controller sendiri, sekali, untuk semua game.

## Matlamat
- Setting → **🎮 Controller**: senarai controller yang disambung (Diset ✓ / Belum), OK = set butang,
  baris "Reset semua ke asal".
- Skrin rakam: "Tekan butang untuk: X (n / N)". Rakam APA SAJA dari controller sasaran: mana-mana
  keycode, atau paksi (arah +/-). Urutan: D-pad atas/bawah/kiri/kanan, A, B, X, Y, L1, R1, L2, R2,
  Start, Select, stick kiri (kiri, atas), stick kanan (kiri, atas).
- Input dari peranti lain (remote): OK = langkau, BACK = batal. Controller sasaran dipilih dengan
  tekan mana-mana butangnya di skrin pertama.
- Disimpan ikut model controller (vendor:product:nama); dibawa dalam profile.txt.
- Dalam game: controller yang diset guna mappingnya; yang belum diset kekal macam sekarang.
  Controller yang diset sentiasa dikira controller (bukan remote).

## Bukan matlamat
- Preset controller; mapping per game; set butang menu utama.

## Pendekatan (dipilih: rakam per model)
1. **Rakam per model controller** — dipilih: berfungsi untuk controller yang tak dikenali, tukar
   controller pun betul.
2. Senarai preset — ditolak: tak bantu controller generik.
3. Satu mapping global — ditolak: rosak bila tukar controller.

## Keputusan builder (panggilan saya)
- Logik mapping (format simpan, terjemah key/paksi → RetroPad) dalam `core/` Kotlin tulen, diuji.
- Paksi dirakam bila |nilai| ≥ 0.5; paksi yang rehat bukan 0 (picu -1) diabaikan dengan ambil
  nilai asas semasa skrin bermula.
- Stick yang dirakam guna dua arah (kiri, atas); kanan/bawah = arah bertentangan pada paksi sama.
