# Mentor Android

Prototype en français pour Pixel 8a et Android 12+ ARM64. Vosk reconnaît la voix sur le téléphone. Le modèle est inclus dans l’APK. Mentor ne demande pas l’accès Internet et n’enregistre pas les conversations. Une recherche confirmée transmet le texte au navigateur et à DuckDuckGo.

## Interface

| Accueil | Préférences | Exemples |
| --- | --- | --- |
| ![Orbe violet et saisie](docs/accueil.png) | ![Choix du nom et de la voix](docs/preferences.png) | ![Commandes par catégorie](docs/exemples.png) |

Aperçus générés sous Android 15 simulé. Les rubans de l’orbe réagissent au niveau sonore du micro quand l’écoute est active. Pour essayer une commande, touche un exemple, modifie le texte si nécessaire puis touche la flèche. Tu peux aussi écrire ta propre demande.

## Essayer sur le Pixel

1. Dans [Actions → Android](https://github.com/ToFpon/mentor-android/actions/workflows/android.yml), ouvre une exécution réussie et télécharge l’archive de test `Mentor-debug-arm64` en étant connecté à GitHub. Décompresse-la, puis ouvre `app-debug.apk`. Les APK de débogage de différentes exécutions peuvent avoir des signatures différentes. Dans ce cas, désinstaller le précédent efface les préférences.
2. Dans les **Préférences** (roue dentée), choisis Mentor, Lola ou Athéna. Reviens à l’accueil, puis active l’écoute et autorise le microphone et les notifications. Attends que le nom s’affiche. Pour changer de nom, arrête d’abord l’écoute.
3. Essaie **« Lola, mets un minuteur de cinq minutes »** avec le nom choisi. Tu peux toujours dire le nom seul, attendre le bip (volume multimédia), puis donner une commande dans les dix secondes. Privilégie cette méthode pour les recherches et les noms propres si la phrase complète échoue.
4. Mentor relit la demande à voix haute. Après le bip de confirmation, réponds **oui** ou **confirme** dans les sept secondes. **Non** et **annule** abandonnent la demande. Le microphone est arrêté pendant la synthèse.
5. Avec Mentor au premier plan, la confirmation ouvre directement l’application concernée. Dans une autre application, touche la notification dans les 30 secondes. Son raccourci est à usage unique et disparaît au verrouillage ou à la prochaine commande. Vérifie le résultat dans Horloge ou enregistre la fiche dans Agenda.

La synthèse utilise une voix française hors ligne installée dans le moteur Android. Si elle est indisponible, si la réponse est incertaine ou si tu gardes le silence, retrouve le texte dans Mentor et touche la flèche à droite de la commande. Pour garder ce mode manuel, arrête l’écoute, décoche « Réponses et confirmation vocales », puis relance l’écoute. La saisie au clavier reste possible sans micro. Attention aux conversations et à la télévision qui peuvent déclencher une fausse confirmation.

| Exemple | Résultat attendu |
| --- | --- |
| Mets une alarme à sept heures et demie | Horloge, prochaine occurrence de 7 h 30 |
| Réveil à six heures quinze | Même alarme à 6 h 15, en une phrase avec « Lola » ou après le bip |
| Minuteur de cinq minutes | Horloge, 300 secondes |
| Recherche recette de crêpes | Navigateur, recherche DuckDuckGo |
| Rendez-vous dentiste demain à quatorze heures | Fiche à enregistrer dans l’agenda, durée proposée d’une heure |
| Météo à Lyon demain | Recherche DuckDuckGo dans le navigateur |
| Allume la lampe torche / Éteins la lampe torche | Flash arrière, autorisation caméra demandée à la première utilisation |
| Mets le volume à cinquante pour cent | Volume multimédia uniquement, y compris les bips |
| Ouvre Horloge | Nom affiché de l’application, espaces et accents ignorés |
| Appelle Paul | Recherche locale avec autorisation Contacts, choix si nécessaire puis composeur. Tu passes toi-même l’appel |
| Itinéraire vers Nantes | Destination transmise à Google Maps dans l’application ou le navigateur |

Pour les commandes en une phrase, une mémoire tampon de dix secondes maximum permet de réécouter la partie après le nom. Aucun fichier audio n’est créé. Si la dictée échoue, Mentor tente une autre lecture avec un vocabulaire limité, notamment pour les alarmes et les minuteurs. Vérifie les chiffres avant de confirmer.

Pour les rendez-vous, précise « aujourd’hui » ou « demain ». Vérifie la date, l’heure et le titre dans l’agenda. Les alarmes ne prennent pas encore de date. Vérifie le résultat dans Horloge.

## Choisir Mentor sur Pixel

1. Dans Mentor, ouvre les **Préférences** avec la roue dentée, puis touche **Assistant par défaut** pour ouvrir les applications par défaut d’Android. Sélectionne **Application d’assistance numérique**, puis **Mentor**. Au retour, le bouton affiche **Assistant par défaut · Mentor** si Android confirme la sélection.
2. Dans **Paramètres → Système → Gestes → Appui prolongé sur le bouton Marche/Arrêt**, choisis l’assistant numérique. Les libellés dépendent de la version Android.
3. Active l’écoute dans Mentor, puis teste l’appui long depuis une autre application, téléphone déverrouillé. Attends le bip et parle directement, sans mot d’activation. Si le micro est coupé, le raccourci ouvre Mentor et te laisse activer l’écoute.
4. Pour revenir à Gemini, choisis de nouveau Google dans les paramètres d’assistance et désactive l’écoute de Mentor.

Cette intégration utilise le rôle Android d’assistant et ACTION_ASSIST. « Hey Google » reste propre à Google. Le comportement du raccourci et des autorisations doit être vérifié sur le téléphone.

## Vérifications sur appareil

- Après activation, ouvrir une autre application et tester chacun des trois noms séparément. Essayer aussi une conversation sans le nom.
- Verrouiller le téléphone et vérifier que le micro est libéré dans le tableau de bord de confidentialité. Rallumer sans déverrouiller, puis déverrouiller et réessayer. Vérifier également la pause pendant un appel.
- Utiliser « Arrêter » dans la notification et vérifier que l’écoute ne reprend plus. Après arrêt du service par Android ou redémarrage, la relancer manuellement.
- Essayer « non », « annule », le silence et une réponse ambiguë. Vérifier qu’aucune application ne s’ouvre. Verrouiller pendant la lecture puis déverrouiller, un « oui » isolé doit rester sans effet.
- Tester l’alarme en mode avion. Vérifier l’absence d’action en cas d’annulation.

Le service au premier plan surveille l’état de l’écran, du verrouillage et du mode audio. La reprise, la consommation et la précision restent à mesurer sur téléphone. L’activité déclare ACTION_ASSIST pour ouvrir l’interface via les raccourcis compatibles.

## Compiler

JDK 17, SDK Android 35, Bash, curl, sha256sum et unzip sous Linux. Définir ANDROID_HOME ou sdk.dir dans local.properties.

```sh
./gradlew testDebugUnitTest assembleDebug
```

Le script model.sh récupère [vosk-model-small-fr-0.22](https://alphacephei.com/vosk/models) et vérifie son SHA-256 avant extraction. [Vosk](https://github.com/alphacep/vosk-api) et le modèle français sont sous licence Apache 2.0. Code de Mentor sous [GPL v3](LICENSE).

Sortie locale dans `app/build/outputs/apk/debug/app-debug.apk`. La CI conserve uniquement un artefact de débogage pendant sept jours. Aucune publication automatique.
