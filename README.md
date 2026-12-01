## Struktur Folder
 
```
PCD_Tugas_Akhir/
├── FriendlySecretSharing.java
├── README.md
├── data/
│   ├── secret/        ← citra rahasia (contoh: baboon.png)
│   └── cover/         ← citra cover (contoh: panda.jpg)
└── output/            ← dibuat otomatis oleh program
```
 
Format input boleh PNG, JPG, atau BMP. Jika ukuran cover berbeda, cover otomatis disesuaikan dengan ukuran citra rahasia. Semua hasil disimpan dalam format PNG agar tidak ada kompresi yang merusak piksel.
 
---
 
## Cara Menjalankan
 
Buka terminal di folder proyek, lalu jalankan:
 
```
javac FriendlySecretSharing.java
java FriendlySecretSharing data/secret/baboon.png data/cover/panda.jpg
```
 
Untuk menyimpan tabel hasil ke file teks:
 
```
java FriendlySecretSharing data/secret/baboon.png data/cover/panda.jpg > hasil_noise.txt
```
 
---
