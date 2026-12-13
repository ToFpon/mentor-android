# Mentor Android

Prototype en français pour Pixel 8a et Android 12+ ARM64. Vosk reconnaît la voix sur le téléphone par défaut. La dictée Android locale est disponible en option. Le modèle est inclus dans l’APK. Mentor ne demande pas l’accès Internet et n’enregistre pas les conversations. Une recherche transmet le texte au navigateur et à DuckDuckGo.

## Interface

| Accueil | Préférences | Exemples |
| --- | --- | --- |
| ![Orbe violet et saisie](docs/accueil.png) | ![Choix du nom et de la voix](docs/preferences.png) | ![Commandes par catégorie](docs/exemples.png) |

Aperçus générés sous Android 15 simulé. Les rubans de l’orbe réagissent au niveau sonore du micro quand l’écoute est active. Pour essayer une commande, touche un exemple, modifie le texte si nécessaire puis touche la flèche. Tu peux aussi écrire ta propre demande.

## Essayer sur le Pixel

1. Dans [Actions → Android](https://github.com/ToFpon/mentor-android/actions/workflows/android.yml), ouvre une exécution réussie et télécharge l’archive de test `Mentor-debug-arm64` en étant connecté à GitHub. Décompresse-la, puis ouvre `app-debug.apk`. Les APK de débogage de différentes exécutions peuvent avoir des signatures différentes. Dans ce cas, désinstaller le précédent efface les préférences.
2. Touche l’orbe ou **Parler à Mentor**. Autorise le micro, attends le bip et dis directement « Réveil à sept heures trente ». Avec Mentor comme assistant par défaut, tu peux aussi utiliser l’appui long depuis une autre application, téléphone déverrouillé.
3. Avec **Actions rapides**, Mentor transmet le réveil à Horloge si la dictée est suffisamment sûre. Vérifie le résultat dans Horloge, car Android ne renvoie pas de preuve de création.
4. Si Mentor demande confirmation, attends le bip et réponds **oui** ou **confirme** dans les sept secondes. **Non** et **annule** abandonnent la demande. Le microphone est arrêté pendant la synthèse.

## Actions rapides

Le [panneau de résultat](docs/resultat.png) grandit vers le haut et affiche la demande. Les commandes suivantes partent sans deuxième validation lorsque **Préférences → Actions rapides** est activé (par défaut).

- **Recherche** affiche la requête puis ouvre le navigateur. Fermer le panneau avant l’ouverture annule l’envoi.
- **Réveil et minuteur** demandent à Horloge de rester en arrière-plan. Le panneau affiche le réveil demandé et le délai estimé ou la fin prévue du minuteur. Il se déploie avant l’envoi et reste huit secondes à l’écran à partir du retour d’Horloge. Android peut aussi afficher son propre message. Les délais sont calculés localement, sans lire les alarmes enregistrées. « Timer de cinq minutes » fonctionne aussi.
- **Lampe torche** utilise l’autorisation caméra au premier usage.
- **Rendez-vous** demande l’accès en lecture et écriture à l’agenda au premier usage. Mentor lit les noms et comptes des agendas visibles et accessibles en écriture pour proposer une destination, sans consulter les événements. S’il y a plusieurs agendas, choisis celui à retenir. Pour modifier ce choix, ouvre **Préférences → Oublier l’agenda choisi**. En cas de refus ou d’absence d’agenda accessible, Mentor ouvre une fiche à enregistrer manuellement. Un événement enregistré peut être synchronisé par le compte choisi.

Avec Vosk, chaque mot doit atteindre 0,85 de confiance Vosk en dictée libre. Ce seuil expérimental ne garantit pas une transcription correcte. Les suggestions du vocabulaire de secours et les autres commandes demandent confirmation. Au clavier ou après correction, la flèche ou **Envoyer** lance directement une action rapide. Désactive **Actions rapides** pour retrouver la confirmation systématique.

## Tester la dictée du Pixel

Active **Préférences → Dictée du panneau → Reconnaissance locale Android** puis utilise l’orbe ou l’appui long. Attends « Je t’écoute · Android ». Les mots provisoires peuvent changer en cours de dictée. Seule la transcription finale peut déclencher une action. Le service Android peut produire un texte différent de celui de Gboard. Si le score de la première proposition manque ou reste sous 0,85, Mentor te demande de confirmer.

Mentor utilise uniquement le service Android sur l’appareil en français. Si le moteur ne démarre pas ou signale une erreur technique, attends le bip de Vosk pour redire ta demande. La détection du nom, les commandes lancées par « Lola » et la confirmation vocale restent sur Vosk. Teste le mode avion pour vérifier la disponibilité du français sur ton téléphone.

Voir aussi [l’étude sur la reconnaissance locale](docs/reconnaissance.md).

## Modes d’écoute

La roue dentée ouvre les **Préférences**. Le mode choisi est mémorisé. Changer de mode arrête l’écoute en cours.

| Mode | Déclenchement | Micro au repos |
| --- | --- | --- |
| À la demande (par défaut) | Orbe, bouton ou raccourci de l’assistant | Coupé |
| Hybride | Mot d’activation dans Mentor, raccourci ailleurs | Actif seulement dans Mentor après activation |
| Permanente | Mot d’activation même dans une autre application, ou raccourci | Actif après activation tant que le téléphone est déverrouillé |

**À la demande** ouvre un [panneau en bas de l’écran](docs/panneau.png) sans permission de superposition. Donne ta commande sans mot d’activation dans les dix secondes. En cas de silence, de fermeture ou de verrouillage, Mentor abandonne la capture. Si une vérification manuelle est requise, le micro est libéré et le texte reste modifiable dans le panneau. Le témoin Android peut rester visible quelques secondes après la fin de la capture.

**Hybride et Permanente** permettent de choisir Mentor, Lola ou Athéna. Reviens à l’accueil puis touche **Activer l’écoute**. Essaie « Lola, mets un minuteur de cinq minutes » ou dis le nom seul et attends le bip avant ta commande. En hybride, quitter Mentor coupe le micro et revenir dans la même session réactive l’écoute. En permanente, autorise aussi les notifications. Pour une commande donnée au mot d’activation en arrière-plan, touche la notification dans les 30 secondes pour lancer l’action. Le raccourci est à usage unique. Pour une action rapide, il ouvre le panneau directement.

**Panneau en arrière-plan** est facultatif. En écoute permanente, ce bouton ouvre les paramètres Android. Choisis Mentor et autorise l’affichage par-dessus les autres applications pour permettre à Mentor de tenter d’ouvrir le panneau automatiquement après une action rapide au mot d’activation. Si Android refuse encore le lancement, la notification reste disponible. Révoque cet accès au même endroit pour revenir au déclenchement par notification. L’appui long fonctionne indépendamment de ce réglage.

La synthèse utilise une voix française hors ligne installée dans le moteur Android. Si elle est indisponible, si la réponse est incertaine ou si tu gardes le silence, retrouve le texte dans Mentor et touche la flèche à droite de la commande. Pour garder ce mode manuel, arrête l’écoute, désactive les actions rapides, décoche « Réponses et confirmation vocales », puis relance l’écoute. La saisie au clavier reste possible sans micro. Attention aux conversations et à la télévision qui peuvent déclencher une fausse confirmation.

| Exemple | Résultat attendu |
| --- | --- |
| Mets une alarme à sept heures et demie | Horloge, prochaine occurrence de 7 h 30 |
| Réveil à six heures quinze | Même alarme à 6 h 15, en une phrase avec « Lola » ou après le bip |
| Minuteur de cinq minutes | Horloge, 300 secondes |
| Recherche recette de crêpes | Navigateur, recherche DuckDuckGo |
| Rendez-vous dentiste demain à quatorze heures | Rendez-vous d’une heure dans l’agenda choisi |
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
3. Teste l’appui long depuis une autre application, téléphone déverrouillé. Le panneau doit apparaître par-dessus celle-ci. Attends le bip et parle directement. Si le raccourci ne fonctionne plus après la mise à jour, sélectionne à nouveau Mentor dans les paramètres.
4. Pour revenir à Gemini, choisis de nouveau Google dans les paramètres d’assistance et désactive l’écoute de Mentor.

Cette intégration utilise le rôle Android d’assistant et ACTION_ASSIST. « Hey Google » reste propre à Google. Le comportement du raccourci et des autorisations doit être vérifié sur le téléphone.

## Vérifications sur appareil

- À la demande, vérifier que le micro reste coupé au repos et après fermeture du panneau. Tester le bouton, l’orbe, le raccourci, dix secondes de silence et une commande confirmée.
- En hybride, activer l’écoute puis ouvrir une autre application. Vérifier la disparition du témoin et la reprise au retour.
- En permanente, ouvrir une autre application et tester chacun des trois noms séparément. Essayer aussi une conversation sans le nom.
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
