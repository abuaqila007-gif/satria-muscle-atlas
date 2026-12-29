# SATRIA Écorché Test Preview

Halaman uji terpisah untuk mengevaluasi model Écorché. Tidak mengubah aplikasi produksi maupun sumber APK.

## Isi pengujian
- Muat model GLB terkompresi Meshopt dari repositori sumber.
- Putar, zoom, dan pilih mesh anatomi.
- Cari nama struktur.
- Saring kelompok otot superficial, otot deep, dan skeleton.
- Warna uji: otot luar biru, otot dalam kuning.

## Deploy sebagai Cloudflare Worker terpisah

Jalankan dari direktori utama repositori pada komputer/Termux yang sudah memiliki Wrangler dan akses akun Cloudflare:

```bash
npx wrangler login
npx wrangler deploy --config wrangler.ecorche.jsonc
```

Nama Worker: `satria-anatomi-ecorche-test`

Worker ini memakai folder `ecorche-test/` sebagai aset statis. Konfigurasi ini terpisah dari `wrangler.jsonc` dan `wrangler.anatomi.jsonc`, sehingga tidak menimpa Worker utama.

## Batasan model

Model sumber memiliki kelompok otot superficial dan deep, serta skeleton. Ini bukan sembilan lapisan anatomi terpisah. Data nama struktur mengikuti metadata model. Periksa hasil visual sebelum mengintegrasikan ke aplikasi utama.

## Atribusi dan lisensi

Écorché — CC BY-SA 4.0. Based on BodyParts3D, © The Database Center for Life Science, CC BY 4.0, and Z-Anatomy by Gauthier Kervyn, CC BY-SA 4.0.
