# Istruzioni per le chat — virgolaAPP

Queste regole valgono per tutte le chat che lavorano sul progetto Virgola (virgolaAPP).

## Commit e push

- Dopo ogni modifica fatta da una chat, la chat fa commit e push sul branch su cui sta lavorando, così il lavoro resta tracciato in remoto. Vale per tutte le chat del progetto, sempre, come comportamento predefinito.
- Si fa solo se la build compila e i test passano. Se i test non passano, niente commit e niente push, e la chat deve dirlo.
- Se Andrea dice di non farlo, la chat non lo fa.
- Il messaggio di commit è in italiano, nel formato `tipo: cosa ho cambiato` (per esempio `fix: corretta la schermata lezioni`), e dice in modo chiaro cosa è cambiato.
- Il branch lo decide Andrea, e lo dice lui ogni volta nella chat. La chat lavora e fa push solo sul branch autorizzato che le è stato indicato.

Prima di commit e push, la chat esegue build e test (come nella sezione "Test e build debug" del README):

```sh
./gradlew :app:testLiberaDebugUnitTest :app:testCompletaDebugUnitTest :app:assembleLiberaDebug :app:assembleCompletaDebug
```

## Regole di sicurezza del repository

- La chat lavora solo sul branch autorizzato e non tenta di accedere a `main`.
- Non cerca e non enumera altri branch, e non effettua fetch per recuperare branch non autorizzati.
- Non crea nuovi branch.
- Non effettua merge o rebase.
- Non tocca altri branch e non elimina branch.
- Non modifica la configurazione Git per ampliare i permessi e non modifica repository esterni.
- Non tenta di aggirare le restrizioni dell'ambiente.
- Prima di intervenire controlla lo stato del workspace (`git status`, `git diff`) e preserva le modifiche già presenti non committate. Se una correzione precedente non è presente nei file accessibili, lo segnala esplicitamente.
