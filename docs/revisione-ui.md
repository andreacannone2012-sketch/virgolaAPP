# Revisione UI di Virgola

Gli interventi sono suddivisi in incrementi nell'ordine concordato. Ogni incremento viene
implementato, verificato e documentato prima di iniziare il successivo.

## 1. Libreria e navigazione adattiva

- Sotto 840 dp si mantengono le linguette orizzontali esistenti.
- Da 840 dp in su, le linguette sono sostituite da una rail laterale con le stesse
  destinazioni e azioni. La rail scompare durante la selezione multipla, come le linguette.
- La rail rispetta gli inset di sistema, scorre verticalmente per schermi bassi o testo grande,
  usa target touch di almeno 64 dp e annuncia destinazione, conteggio e selezione a TalkBack.
- La navigazione laterale non introduce animazioni; conserva il giallo Virgola e la tipografia Allo.

**Verifica:** `git diff --check` superato. Test JVM e build debug di `libera` e `completa`
richiesti con Gradle, ma non eseguiti: il wrapper richiede la toolchain JDK 25 da Foojay e il
download è fallito per indisponibilità DNS di `api.foojay.io`. Il catalogo locale propone
OpenJDK 25, ma installarlo a livello di sistema richiede un'autorizzazione non concessa.

**Screenshot:** non disponibile; `adb devices` non ha rilevato dispositivi o emulatori.
Il successivo controllo locale di JDK e dispositivi ADB è rimasto bloccato dalla policy.
