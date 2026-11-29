# 🏆 SportsTimePR

App Android para ver canales de deportes desde listas **M3U**, separados automáticamente por categoría:

🏀 NBA / Baloncesto · ⚾ MLB / Béisbol · 🏈 NFL · 🏒 NHL · ⚽ Soccer · 🎾 Tennis · 🏎️ Fórmula 1 / Motor · 🤼 WWE · 🥋 UFC / MMA · 🥊 Boxeo · ⛳ Golf · 🎓 NCAA · 🏅 Otros deportes

## Cómo se usa
1. **Listas** → añade la URL de tu lista M3U (puedes tener varias).
2. **⟳ Actualizar** → descarga todas las listas y reparte cada canal en su deporte. Al terminar muestra cuántos canales hay en cada categoría.
3. Toca una categoría arriba para filtrar, o usa el buscador.
4. Toca un canal para verlo. **Mantén presionado** para añadirlo a ★ Favoritos.

La clasificación usa el `group-title`, el nombre y el `tvg-id` de cada canal. Soporta `#EXTVLCOPT` (User-Agent / Referer) y URLs con `|User-Agent=...`.

## Compilar la APK
Cada vez que subes cambios a `main`, GitHub Actions compila la APK y la publica en **Releases** (`SportsTimePR.apk`).
También puedes lanzarla a mano en **Actions → Build APK → Run workflow**.
