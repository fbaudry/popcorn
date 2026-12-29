# Profil ART de navigation TV

[Le profil de l’application](../app/src/main/baseline-prof.txt) complète ceux des bibliothèques. Il vise la navigation entre pages, l’accueil, les rangées, les tuiles de la grille et le bandeau de tri. Les 27 règles désignent des classes précises. Les jokers absorbent les paramètres générés par Compose et les suffixes Kotlin.

Les marqueurs `H` et `P` désignent des méthodes fréquentes après démarrage selon la [syntaxe Android](https://developer.android.com/topic/performance/baselineprofiles/manually-create-measure). Cette sélection manuelle s’appuie sur les parcours TV observés. La présence du profil dans l’APK ne démontre ni sa compilation par Fire OS ni un gain de fluidité.

## Contrôle local

Dans le contrôle effectué avant intégration, le profil debug initial couvrait 41 124 méthodes, dont zéro de Popcorn. Avec les règles, les APK debug et release non signé en couvrent 41 157, dont 33 de Popcorn. Ces nombres peuvent varier avec le code et les outils. Vérifier les noms après une modification de navigation.

```bash
./gradlew --offline --max-workers=2 :app:assembleDebug :app:assembleRelease
python3 - app/build/outputs/apk/debug/app-debug.apk <<'PY'
import sys, struct, zipfile, zlib
apk = zipfile.ZipFile(sys.argv[1])
profile = apk.read("assets/dexopt/baseline.prof")
assert profile[:8] == b"pro\x00010\x00"
count, original, length = struct.unpack_from("<BII", profile, 8)
data = zlib.decompress(profile[17:])
assert len(profile) == 17 + length and len(data) == original
headers, pos = [], 0
for _ in range(count):
    n, classes, hot, checksum, methods = struct.unpack_from("<HHIII", data, pos)
    pos += 16
    headers.append((data[pos:pos+n].decode(), classes, hot, checksum, methods))
    pos += n
total = app = 0
for file, classes, hot, checksum, methods in headers:
    dex = apk.read(file)
    def u32(off):
        return struct.unpack_from("<I", dex, off)[0]
    def string(index):
        p = u32(u32(60) + 4 * index)
        while dex[p] >= 128:
            p += 1
        return dex[p+1:dex.index(b"\0", p+1)].decode("utf-8", "replace")
    assert checksum == apk.getinfo(file).CRC and methods == u32(88)
    end, index, marked = pos + hot, 0, set()
    while pos < end:
        delta, caches = struct.unpack_from("<HH", data, pos)
        assert caches == 0
        pos += 4
        index += delta
        marked.add(index)
    pos += classes * 2
    for bit in range(2 * methods):
        if data[pos + bit // 8] & (1 << (bit % 8)):
            marked.add(bit % methods)
    pos += (2 * methods + 7) // 8
    for index in sorted(marked):
        owner, _, name = struct.unpack_from("<HHI", dex, u32(92) + 8 * index)
        descriptor = string(u32(u32(68) + 4 * owner))
        if descriptor.startswith("Lcom/popcorn/live/"):
            print(descriptor + "->" + string(name))
            app += 1
    total += len(marked)
assert pos == len(data)
print("Méthodes du profil", total, "dont Popcorn", app, "octets", len(profile))
PY
```

Le contrôle lit le format ART `010` sans caches en ligne produit ici. Il vérifie les CRC et relie les index des méthodes aux tables DEX de l’APK. Pour la variante release, remplacer le chemin par `app/build/outputs/apk/release/app-release-unsigned.apk`.

Comparer les parcours à catalogue, version et conditions de compilation identiques sur un appareil de test. Pour annuler, retirer les règles de l’application et reconstruire l’APK. Les profils des bibliothèques restent présents.

## Premier aperçu du tri A–Z

Dans **Tous les films** sans autre filtre, au-delà de 1 000 affiches, choisir **Titre A–Z** déclenche une lecture locale de la première page en parallèle du calcul des filtres. L’index existant fournit les titres commençant par un chiffre, puis si nécessaire par A, en tenant compte des articles français. La grille ne publie la page qu’après avoir couvert toute la plage pertinente et obtenu 40 affiches distinctes, dans le même ordre numérique et avec les mêmes éditions que le tri complet.

Si la lecture dépasse 4 096 candidats, si le catalogue change ou si la plage est insuffisante, la grille attend le tri complet. Les effectifs par filtre, les sauts par lettre et le défilement au-delà de la première page attendent aussi ce calcul. Le compteur global conserve le nombre réel d’affiches.

Sur TV, mesurer séparément le délai entre → et les premières affiches triées, puis celui de disponibilité de **Aller à**. Tester l’annulation avant la fin et la continuité après la quarantième affiche. Le contrôle automatisé compare les 40 premiers identifiants avec le tri intégral et vérifie l’annulation pendant le calcul.
