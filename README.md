# Mentor Android

Assistant vocal en français pour Pixel 8a et Android 12+ ARM64. Android transcrit toutes les commandes et les réponses sur l’appareil. Le modèle Vosk inclus sert à repérer le nom d’activation. Mentor ne demande pas l’accès Internet et n’enregistre pas les conversations. Une recherche web transmet la question au navigateur et à DuckDuckGo. Une demande météo peut transmettre la ville à l’application météo.

## Interface

| Accueil | Préférences | Exemples |
| --- | --- | --- |
| ![Orbe violet et saisie](docs/accueil.png) | ![Choix du nom et de la voix](docs/preferences.png) | ![Commandes par catégorie](docs/exemples.png) |

**Préférences → Couleurs** change la teinte de l’orbe, des boutons et du panneau : violet (par défaut), bleu, turquoise, vert, ambre, rose, ou « Système » (Material You, d’après le fond d’écran). Le verre sombre et les textes restent les mêmes. Aperçus générés sous Android 15 simulé. Les rubans de l’orbe réagissent au niveau sonore du micro quand l’écoute est active. Pour essayer une commande, touche un exemple, modifie le texte si nécessaire puis touche la flèche. Tu peux aussi écrire ta propre demande.

## Essayer sur le Pixel

1. Ouvre les [versions de Mentor Android](https://github.com/ToFpon/mentor-android/releases) et télécharge l’APK ARM64 signé lorsqu’il est proposé. Si une version de test est installée, note tes préférences et désinstalle-la d’abord. Sa signature est différente et sa désinstallation efface les réglages. Ouvre ensuite l’APK et suis les indications d’Android.
2. Touche l’orbe ou **Parler à Mentor**. Autorise le micro, attends le bip et dis directement « Réveil à sept heures trente ». Avec Mentor comme assistant par défaut, tu peux aussi utiliser l’appui long depuis une autre application, téléphone déverrouillé.
3. Mentor transmet le réveil à Horloge dès que la commande finale correspond à un réveil valide. Vérifie le résultat dans Horloge, car Android ne renvoie pas de preuve de création.
4. Le bip simple indique que le micro écoute. En mode hybride ou permanent, pour confirmer un appel à la voix, attends le double bip et réponds **oui**, **confirme** ou **je confirme**. Les transcriptions « confirmer » et « confirmé » sont aussi acceptées. **Non** et **annule** abandonnent la demande. Le microphone est arrêté pendant la synthèse.

## Mes widgets

Dans **Préférences → Mes widgets → Ajouter un widget**, saisis une phrase par ligne sans le nom d’activation. Par exemple, pour le même lecteur, entre « Ma musique », « Lecteur audio » et « Musicolet » sur trois lignes. Mentor montre ensuite tes applications, comme le fait Android : touche Musicolet pour voir ses widgets, puis choisis le 4 × 2. Autorise l’ajout si Android le demande et termine sa configuration. Tu peux dire « Lola, ma musique » ou écrire « Ma musique » dans Mentor.

- **Hauteur** — Auto reprend le nombre de lignes annoncé par le fournisseur quand il est disponible. Pour un format 4 × 2, essaie 2 lignes. La largeur reste celle du panneau.
- **Fermeture** — 10, 30 ou 60 secondes, ou manuelle avec la croix. Le panneau se ferme aussi quand tu le quittes ou que le téléphone se verrouille.
- **Configurer** — modifie les phrases, la taille et la durée, remplace le widget ou retire-le. L’interrupteur permet de le désactiver sans perdre ses réglages. Les phrases restent réservées, même pendant la désactivation.
- **Déclenchement** — la phrase entière doit correspondre. La casse, les accents et la ponctuation sont normalisés. Les commandes intégrées restent prioritaires.
- **Confidentialité** — uniquement téléphone déverrouillé. Mentor héberge une instance indépendante du bureau. Les données, les autorisations et les boutons restent gérés par l’application choisie. Par exemple, « Ma maison » peut afficher un widget Smart Life si Android le propose. La phrase seule ne commande aucun appareil.

### Widgets natifs et tableaux de bord

Sur téléphone déverrouillé, dis « Mon agenda », « Mes anniversaires » ou « Mon résumé du matin ». Le contenu défile dans la fenêtre de Mentor. Les widgets Android déjà configurés conservent leurs phrases et leur apparence.

- **Agenda** — choisis Jour, 7, 30 ou 90 jours, aujourd’hui inclus. Essaie aussi « Mon agenda sur 90 jours » ou « Qu’est-ce que j’ai cette semaine ? ». Les événements passés du jour sont atténués. La pastille reprend la couleur de l’événement. Touche une ligne pour ouvrir sa fiche dans ton application de calendrier. Les anniversaires sont repérés d’après le titre ou le nom du calendrier. La consultation requiert uniquement la lecture du calendrier.
- **Personnalisation** — dans **Préférences → Mes widgets → Widgets natifs**, touche un tableau puis **Personnaliser**, ou choisis **Créer un tableau**. La première phrase sert aussi de titre. Coche les rubriques souhaitées, remonte-les avec les flèches et touche les réglages pour changer la période, le nombre de résultats par rubrique, la hauteur et le délai de fermeture. Par défaut, la fermeture est manuelle. Le widget météo reprend celui configuré dans Mes widgets.
### Notes personnelles

Dis « Note acheter du pain », « Prends une note : appeler Paul » ou saisis la commande au clavier. Le texte est enregistré tel qu’il est compris, sans exécuter son contenu. « Mes notes » ouvre la liste. Touche **＋ Nouvelle note** pour écrire, ou une note existante pour la modifier ou la supprimer après confirmation. Une dictée de note peut durer jusqu’à une minute. Si Android ne rend pas de résultat final, le texte entendu s’affiche pour vérification, sans être enregistré. Le texte en cours de saisie est gardé en brouillon si le panneau se ferme (appel, rotation, toucher à côté). La note enregistrée reste intacte et le bouton **Annuler** efface le brouillon.

Les notes restent dans le stockage privé de Mentor. Elles ne sont ni synchronisées ni sauvegardées en ligne. Une désinstallation ou un effacement des données les supprime, y compris au passage de la version de test à la version officielle.

### Notifications récentes et derniers mails notifiés

1. Dans **Préférences → Mes widgets → Widgets natifs**, choisis les sources dans **Applis · Notifications récentes** et **Applis · Mails notifiés**. Les deux sélections sont indépendantes et vides par défaut.
2. **Accès aux notifications** ouvre les réglages Android si tu souhaites autoriser cette fonction. Android peut donner au service un accès étendu aux notifications, même hors des applications choisies. La sélection est un filtre de Mentor. Cet accès est révocable dans Android et facultatif pour les autres tableaux.
3. Dis « Mes notifications » ou « Derniers mails notifiés ». Les tableaux affichent les notifications encore actives du profil courant, des plus récentes aux plus anciennes, sans conserver d’historique. Les notifications permanentes ou marquées secrètes sont exclues. Une alerte de service peut apparaître avec les mails. Touche la ligne pour ouvrir l’application si elle fournit une action compatible.

Mentor ne se connecte à aucune boîte mail. Les tableaux ne sont pas lus à haute voix et ne sont disponibles que téléphone déverrouillé. Si Play Protect bloque l’installation de cet APK de test, garde la protection activée et conserve la version officielle.

## Actions rapides

Le [panneau de résultat](docs/resultat.png) grandit vers le haut et affiche la demande. Mentor demande confirmation pour les trajets vers une adresse précise. Pour les appels, le comportement dépend du mode d’écoute. Les autres commandes reconnues partent directement, à la voix comme au clavier.

- **Recherche web** ouvre DuckDuckGo pour les questions reconnues (« Qui a inventé le cinéma ? », « Quand est né Jésus ? », « Quelle est la capitale du Canada ? »). Pour tout autre sujet, dis « cherche » suivi de tes mots-clés. Une phrase inconnue ou une commande incomplète ne déclenche pas automatiquement de recherche. « Cherche pas ça » ne cherche rien. Si tu as donné l’accès aux contacts, une question ou une météo qui en cite un (« Où habite Julie ? », « Quel temps fait-il chez Julie ? ») attend aussi ton accord, comme un itinéraire « chez Julie ». La comparaison se fait sur le téléphone. Une question personnelle (« Quel est mon solde ? », « Quelle heure est-il ? ») ou adressée à Mentor ne part jamais seule : elle s’affiche, et seule ta confirmation de ce texte exact l’envoie. Ferme le panneau avant l’ouverture pour annuler.
- **Widget météo (facultatif)**. Dans **Préférences → Mes widgets → Choisir le widget météo**, sélectionne le format souhaité. Autorise l’ajout si Android le demande et termine la configuration proposée par le fournisseur. Le widget appartient à Mentor. Tu n’as rien à installer sur l’écran d’accueil. Tu peux la remplacer ou la retirer dans les préférences.
- Sur téléphone déverrouillé, « Météo » ou « Quel temps fait-il ? » agrandit le panneau pour afficher le widget pendant 30 secondes par défaut. Le bouton **Ouvrir la météo** reste disponible. La ville, le contenu et la fréquence d’actualisation dépendent de l’application choisie. Mentor ne lit pas les valeurs du widget à voix haute. Certains widgets peuvent ne pas être proposés par Android ou nécessiter une configuration dans leur application.
- **Sans widget disponible**, lors d’une demande commencée sur écran verrouillé ou avec une ville ou une période précisée, Mentor conserve le fonctionnement habituel. « Météo » ouvre une application météo compatible. À partir d’Android 13, Mentor consulte la catégorie météo du système. Il reconnaît aussi le lanceur de Météo Pixel. Pour « météo pour Brest », Mentor ne transmet la ville qu’à une application météo qui déclare une activité de recherche accessible. Si plusieurs applications conviennent, un choix peut apparaître. Sans application compatible ou pour une période comme « demain », Mentor recherche la prévision sur DuckDuckGo. Mentor ne demande pas ta position.
- **Réveil et minuteur** demandent à Horloge de rester en arrière-plan. Le panneau affiche le réveil demandé et le délai estimé ou la fin prévue du minuteur. Il se déploie avant l’envoi et reste huit secondes à l’écran à partir du retour d’Horloge. Android peut aussi afficher son propre message. Les délais sont calculés localement, sans lire les alarmes enregistrées. « Timer de cinq minutes » fonctionne aussi.
- **Lampe torche** utilise l’autorisation caméra au premier usage.
- **Prochain rendez-vous** fonctionne sur téléphone déverrouillé. « Quelle est ma prochaine réunion ? » et « C’est quand mon prochain rendez-vous ? » donnent le titre et l’horaire du prochain événement à venir dans les 90 jours, tous agendas visibles confondus. Android ne distingue pas systématiquement les réunions des autres rendez-vous. Les événements récurrents sont pris en compte. Les journées entières, événements déjà commencés, annulés ou refusés sont ignorés. Mentor demande uniquement la lecture pour cette commande, sans envoyer la question ni le résultat au navigateur. Si les réponses vocales sont activées, le titre est prononcé à voix haute.
- **Journée et anniversaires** sur téléphone déverrouillé. « Qu’est-ce que j’ai aujourd’hui ? » et « Qu’est-ce que j’ai demain ? » listent la journée entière, y compris les rendez-vous passés ou en cours. « Quel est mon prochain événement ? » inclut les journées entières dès aujourd’hui et les prochains horaires sur 90 jours. « Quel est le prochain anniversaire ? » cherche sur 366 jours les titres ou noms d’agendas contenant « anniversaire », « anniv » ou « birthday ». Seuls les événements visibles dans l’agenda Android sont accessibles. Les anniversaires enregistrés uniquement dans les contacts peuvent manquer. Les réponses vocales lisent les titres si elles sont activées.
- **Déplacement et suppression** sur téléphone déverrouillé, avec accès en lecture et écriture. Essaie « Décale mon rendez-vous dentiste de trente minutes », « Avance mon prochain rendez-vous d’une heure », « Déplace le rendez-vous dentiste au 14 janvier à 15 h » ou « Supprime mon rendez-vous dentiste de demain ». Une nouvelle heure seule conserve le jour. La durée reste inchangée. Mentor propose les rendez-vous à venir avec horaire sur 90 jours, ou ceux du jour demandé. Choisis en cas de doublon puis contrôle le titre, l’agenda et la date. **Seul le bouton Déplacer ou Supprimer valide la modification**, qui peut être synchronisée sur tes autres appareils. Pour les séries, invitations et agendas en lecture seule, utilise ton application d’agenda.
- **Création de rendez-vous** demande l’accès en lecture et écriture à l’agenda au premier usage. Mentor lit les noms et comptes des agendas visibles et accessibles en écriture pour proposer une destination, sans consulter les événements. S’il y a plusieurs agendas, choisis celui à retenir. Pour modifier ce choix, ouvre **Préférences → Oublier l’agenda choisi**. En cas de refus ou d’absence d’agenda accessible, Mentor ouvre une fiche à enregistrer manuellement. Un événement enregistré peut être synchronisé par le compte choisi. Mentor y ajoute un rappel 30 minutes avant et le signale si l’agenda le refuse.
- **Applications et volume** partent directement. Si plusieurs applications correspondent, choisis celle à ouvrir.
- **Trajets** vers une ville ou un lieu simple comme « la gare » partent directement. Si Mentor repère un numéro en début de destination ou un type de voie comme « rue » ou « avenue », le panneau affiche l’adresse. Corrige-la si besoin, puis touche **Confirmer l’adresse**. La croix annule la demande. Cette détection locale ne vérifie pas que l’adresse existe.

Android reçoit la destination via `geo:`. Si plusieurs applications compatibles sont installées, Android peut proposer un choix ponctuel ou mémoriser ton choix. Si une seule application convient ou si un choix par défaut existe, elle peut s’ouvrir directement. Selon l’application, touche ensuite **Itinéraire** ou **Démarrer**. Si aucune application ne gère `geo:`, Mentor utilise le lien Google Maps comme auparavant.

Seule la transcription finale peut déclencher une action, même si Android renvoie un score faible ou aucun score. Une erreur de dictée peut donc lancer une action involontaire. L’ancien interrupteur **Actions rapides** a été retiré.

## Dictée locale du Pixel

Le service français sur l’appareil est utilisé systématiquement, même si l’ancienne option était désactivée. Au bouton ou avec l’orbe, attends « Je t’écoute · Android ». Après le nom seul, attends le bip. Dans les deux cas, la dictée du Pixel prend le micro. Lorsqu’une confirmation est nécessaire, le Pixel transcrit aussi la réponse.

Pour une commande en une phrase comme « Lola, minuteur de cinq minutes », Mentor transmet au moteur local l’extrait audio qui commence par le nom. Cette fonction nécessite Android 13 ou plus récent et dépend du service de dictée installé. La dictée du Pixel sert aussi de deuxième juge : la commande ne part que si la transcription commence bien par le nom (une interjection comme « hé » ou « OK » est tolérée, de même que « Menteur » ou « Téna », vus en vrai). Vosk, avec sa grammaire fermée, prend pour le nom tout son qui lui ressemble (« maintenant », « mon tort »…). Sans cette vérification, une conversation ou la télévision pouvait réveiller Mentor et lancer une action rapide. Quand Vosk reconnaît le nom seul, Mentor passe directement à la dictée en direct et émet le bip dès que le micro est prêt. Android peut laisser vide la transcription d’un nom isolé. Dans ce mode, un faux déclenchement reste possible et seule la phrase entendue après le bip peut lancer une action.

Si le service de dictée ne sait pas lire l’extrait (Android 12, autre service), le nom ne peut pas être vérifié : Mentor indique « Répète la commande après le bip » et le dit à voix haute si les réponses vocales sont activées et la voix disponible. Si la dictée locale est indisponible, vérifie que le français est installé ou utilise le clavier. Mentor ne bascule pas vers un service en ligne.

Voir aussi [l’étude sur la reconnaissance locale](docs/reconnaissance.md).

## Modes d’écoute

La roue dentée ouvre les **Préférences**. Le mode choisi est mémorisé. Changer de mode arrête l’écoute en cours.

| Mode | Déclenchement | Micro au repos |
| --- | --- | --- |
| À la demande (par défaut) | Orbe, bouton ou raccourci de l’assistant | Coupé |
| Hybride | Mot d’activation dans Mentor, raccourci ailleurs | Actif seulement dans Mentor après activation |
| Permanente | Mot d’activation même dans une autre application, ou raccourci | Actif après activation tant que le téléphone est déverrouillé |

### Sur l’écran verrouillé du Pixel

1. Déverrouille le téléphone, teste la dictée une fois et autorise le microphone. Pour la torche, accorde aussi la permission caméra en essayant la commande.
2. Dans **Préférences**, sélectionne **À la demande** et active **À la demande sur écran verrouillé** (désactivé par défaut).
3. Choisis Mentor comme assistant numérique par défaut. Après une mise à jour, sélectionne **Aucun** puis **Mentor** si les préférences n’affichent pas **Service vocal actif**. Configure l’appui long sur Marche/Arrêt pour appeler l’assistant.
4. Réveille l’écran sans déverrouiller et maintiens Marche/Arrêt. Quand Android identifie le bouton physique ou le geste système ou appelle directement le service de verrouillage, la dictée démarre dès l’ouverture du panneau. Attends le bip et dis « réveil à 7 h 30 ». Si l’origine du geste est incertaine, touche **Parler à Mentor** pour activer le micro.
5. Si le panneau affiche **Session · code 0, 1, 2 ou 3**, Android ne précise pas la source. Tu peux activer **Écoute directe sans geste identifié** dans les préférences. Chaque ouverture de ce type par le service système pourra alors démarrer le micro sur écran verrouillé, même sans appui long vérifiable. Les appels externes restent manuels.
6. Si seul le vibreur réagit, vérifie dans **Préférences → Assistant Android** si le nombre d’appels reçus a augmenté. La ligne **Dernier appel** indique la dernière étape atteinte. Le compteur et cette indication sont en mémoire et disparaissent au redémarrage du processus. Le système peut ne pas transmettre le geste sur certains appareils.
7. Autre accès possible depuis **Ajouter la tuile Mentor**. Déroule les réglages rapides et touche **Mentor**. Si Android indique que la tuile est déjà présente, cherche-la dans les pages actives des réglages rapides.

Toute personne ayant accès au téléphone peut alors demander une alarme, un minuteur ou la torche. Pour « météo pour Brest », Android demande de déverrouiller le téléphone. Mentor ouvre ensuite l’application météo ou le navigateur sans redemander la ville. Si tu annules ou si le délai de 30 secondes expire, la recherche est abandonnée. Pour les autres commandes, déverrouille le téléphone puis répète la demande. Aucune écoute permanente sur écran verrouillé. Éteindre l’écran ou quitter le panneau annule la capture. Android peut imposer le déverrouillage pour ouvrir un panneau ou transmettre la demande à Horloge. Vérifie le résultat dans Horloge.

**À la demande** ouvre un [panneau en bas de l’écran](docs/panneau.png) sans permission de superposition. Donne ta commande sans mot d’activation après le bip. En cas de silence, de fermeture ou de verrouillage, Mentor abandonne la capture. Si une vérification manuelle est requise, le micro est libéré et le texte reste modifiable dans le panneau. Le témoin Android peut rester visible quelques secondes après la fin de la capture.

**Hybride et Permanente** permettent de choisir Mentor, Lola ou Athéna. Reviens à l’accueil puis touche **Activer l’écoute**. Essaie « Lola, mets un minuteur de cinq minutes » ou dis le nom seul et attends le bip avant ta commande. En hybride, quitter Mentor coupe le micro et revenir dans la même session réactive l’écoute. En permanente, autorise aussi les notifications. En mode permanent, le panneau s’ouvre dès que le nom est reconnu de façon stable. Il affiche la dictée au fil des résultats fournis par Android, puis l’action ou la demande de confirmation dans la même fenêtre. Fermer le panneau pendant la dictée annule la demande.

**Panneau en arrière-plan** est facultatif. En écoute permanente, si l’autorisation manque, touche **Autoriser le panneau flottant** sur l’accueil. Vérifie cet accès après une réinstallation. Choisis Mentor et autorise l’affichage par-dessus les autres applications pour permettre à Mentor de tenter d’ouvrir le panneau dès le mot d’activation. Si Android bloque le panneau, une notification « Action en attente » précise s’il faut lancer, confirmer ou corriger la commande. Touche-la dans les 30 secondes. Le raccourci est à usage unique, sans texte dicté sur l’écran verrouillé. Révoque cet accès au même endroit pour revenir au déclenchement par notification. L’appui long fonctionne indépendamment de ce réglage.

### Voix et actions rapides

Dans **Préférences**, deux réglages sont indépendants.

- **Réponses vocales** annonce le résultat après l’action, y compris pour les actions rapides et les commandes autorisées sur écran verrouillé. Pour les réveils et minuteurs, Mentor reprend l’heure ou la durée demandée (« Je programme ton réveil pour 7 heures 30 »). Android ne confirme pas à Mentor que la programmation a abouti. Après enregistrement, déplacement ou suppression d’un rendez-vous, Mentor prononce son titre et, pour une création ou un déplacement, la date et l’heure. Si la fiche reste à enregistrer, Mentor te le rappelle. Les recherches, adresses et numéros de téléphone ne sont pas relus dans ces annonces.
- **Confirmation vocale des appels** en mode hybride ou permanent permet de répondre « oui » ou « non » avant de préparer un appel. Si tu désactives cette option, tu confirmes à l’écran.

Les deux réglages de voix reprennent la valeur de l’ancien interrupteur à la mise à jour. La synthèse utilise une voix française hors ligne installée dans le moteur Android. En son absence, le résultat reste affiché. Une nouvelle dictée interrompt l’annonce en cours. L’écoute du mot d’activation se met en pause pendant la synthèse.

**À la demande, téléphone déverrouillé**, dis « appelle Paul ». Si un seul numéro ordinaire correspond au nom dicté, Mentor lance l’appel, si tu as dit son nom complet ou son premier prénom. Sinon, par exemple « Marie » pour Anne-Marie ou « Dupont » pour Paul Dupont, il montre d’abord le contact. Android demande les autorisations Contacts puis Téléphone lors de la première utilisation. Si tu refuses Téléphone, le composeur s’ouvre sans appeler. Si tu refuses Contacts, la recherche s’arrête.

« Qui appeler ? » apparaît si plusieurs résultats correspondent ou si le nom dit n’est pas certain. Touche le numéro à appeler ou annule. Mentor se fie à la transcription finale, même si le score de dictée est faible. Une erreur de transcription peut donc appeler un autre contact. Sans résultat, répète la demande avec le nom complet. Les numéros courts ou spéciaux passent par le composeur. Un numéro dicté (« Appelle le 15 », « Appelle le 02 99… ») ou un service d’urgence français (« les pompiers », « le SAMU », « la police ») s’affiche aussi dans le composeur, dans tous les modes et sans accès aux contacts. Mentor ne lance jamais cet appel.

**En mode hybride ou permanent**, seule une réponse affirmative complète prépare le numéro, même si le score de dictée est faible. Le bouton d’appel du téléphone reste nécessaire. En cas de silence ou de réponse ambiguë, vérifie le texte dans le panneau. Le bouton **Confirmer** valide la commande affichée en une fois. La saisie au clavier reste possible sans micro. Attention aux conversations et à la télévision qui peuvent déclencher une fausse confirmation.

| Exemple | Résultat attendu |
| --- | --- |
| Mets une alarme à sept heures et demie | Horloge, prochaine occurrence de 7 h 30 |
| Réveil à six heures quinze | Même alarme à 6 h 15, en une phrase avec « Lola » ou après le bip |
| Minuteur de cinq minutes | Horloge, 300 secondes |
| Minuteur d’une heure et demie | Horloge, 90 minutes. Aussi « 1 h 30 », « une demi-heure », « un quart d’heure » |
| Réveille-moi à huit heures moins le quart | Horloge, 7 h 45. « Une heure moins dix », ambigu, est refusé |
| Réveille-moi dans vingt minutes | Minuteur de 20 minutes |
| Réveil à midi | Horloge, 12 h 00. Aussi « minuit », « midi et demie » |
| Alarme pour sept heures du soir | Horloge, 19 h 00. Aussi « de l’après-midi », « du matin » |
| Réveille-moi demain à six heures | Horloge, 6 h 00, seulement si la prochaine 6 h tombe bien demain (sinon à vérifier). Aussi « demain matin », « demain soir » |
| Minuteur pour dix minutes | Horloge, 600 secondes. Aussi « minuteur dans cinq minutes » |
| Recherche recette de crêpes | Navigateur, recherche DuckDuckGo. Aussi « lance une recherche sur… » |
| Rendez-vous dentiste le 14 janvier à 15h | Rendez-vous à la prochaine date correspondante |
| Quelle est ma prochaine réunion ? | Prochain rendez-vous avec horaire, téléphone déverrouillé |
| Rendez-vous dentiste demain à quatorze heures | Rendez-vous d’une heure dans l’agenda choisi |
| Météo | Widget configuré sur téléphone déverrouillé, sinon application météo ou recherche web |
| Météo pour Lyon | Recherche dans une application météo compatible ou sur le Web |
| Météo à Lyon demain | Recherche web avec la ville et le jour |
| Quelle est la date de naissance de Jésus ? | Recherche web directe, également avec « la date de naissance de Jésus » |
| Allume la lampe torche / Éteins la lampe torche | Flash arrière, autorisation caméra demandée à la première utilisation |
| Mets le volume à cinquante pour cent | Volume multimédia uniquement, y compris les bips. Aussi « mets le son à 50 % » |
| Ouvre Horloge | Nom affiché de l’application, espaces et accents ignorés. Aussi « ouvre l’appareil photo », « ouvre-moi la calculatrice » |
| Appelle le dentiste | Le contact « Dentiste » si aucun ne s’appelle « le dentiste ». Mentor montre toujours ce contact avant d’appeler (« Le Roy » n’est pas « Roy ») |
| Appelle Paul | À la demande, appel vocal direct si le numéro est unique. Au clavier ou dans les autres modes, confirmation puis composeur |
| Itinéraire vers Nantes | Ouverture directe de la destination. Aussi « trajet pour Nantes » ou « navigue vers Nantes » |
| Naviguer vers 34 rue du Potager à Lalaland | Adresse modifiable à confirmer avant l’ouverture de la carte |

« S’il te plaît » et « merci » sont ignorés au début ou à la fin d’une commande, jamais dans une note, une recherche ou une question web.

Pour les commandes en une phrase, une mémoire tampon de dix secondes maximum permet de réécouter la phrase avec le nom. Aucun fichier audio n’est créé.

Un rendez-vous d’aujourd’hui doit être à venir. Pour les rendez-vous, précise « aujourd’hui », « demain », « après-demain », un jour de la semaine (le prochain à venir) ou une date avec le mois en toutes lettres. Le « à » est facultatif. Tu peux dire « rendez-vous dentiste demain 14 h », « rendez-vous dentiste le 14 janvier à 15 h » ou « ajoute un rendez-vous Dr Martin le premier mars 2028 à 9 h 30 ».

Sans année, Mentor choisit la prochaine date correspondante. Si le jour demandé est aujourd’hui et que l’heure est passée, précise l’année voulue. Mentor refuse les dates impossibles et les dates passées avec année explicite. Vérifie la date, l’heure et le titre dans l’agenda.

Les alarmes acceptent « demain » seulement quand la prochaine occurrence de l’heure tombe demain : Horloge règle toujours la prochaine occurrence, un « demain à 7 h » dit à 5 h sonnerait le jour même. Vérifie le résultat dans Horloge.

## Choisir Mentor sur Pixel

1. Dans Mentor, ouvre les **Préférences** avec la roue dentée, puis touche **Assistant par défaut** pour ouvrir les applications par défaut d’Android. Sélectionne **Application d’assistance numérique**, puis **Mentor**. Au retour, le bouton affiche **Assistant par défaut · Mentor** si Android confirme la sélection.
2. Dans **Paramètres → Système → Gestes → Appui prolongé sur le bouton Marche/Arrêt**, choisis l’assistant numérique. Les libellés dépendent de la version Android.
3. Teste l’appui long depuis une autre application, téléphone déverrouillé. Le panneau doit apparaître par-dessus celle-ci. Attends le bip et parle directement. Si le raccourci ne fonctionne plus après la mise à jour, sélectionne à nouveau Mentor dans les paramètres.
4. Pour revenir à Gemini, choisis de nouveau Google dans les paramètres d’assistance et désactive l’écoute de Mentor.

Cette intégration utilise le rôle Android d’assistant, VoiceInteractionService et ACTION_ASSIST. Le service demande à Android de désactiver la transmission du contenu de l’écran et des captures. Il ne maintient pas le micro ouvert. « Hey Google » reste propre à Google. Le comportement du raccourci et des autorisations doit être vérifié sur le téléphone.

## Vérifications sur appareil

- À la demande, vérifier que le micro reste coupé au repos et après fermeture du panneau. Tester le bouton, l’orbe, le raccourci, le silence et une commande confirmée.
- En hybride, activer l’écoute puis ouvrir une autre application. Vérifier la disparition du témoin et la reprise au retour.
- Tester « alarme à 15h30 » depuis l’accueil et après « Lola ». Vérifier une seule transmission à Horloge. Refaire le test sans autorisation de superposition et vérifier le raccourci de notification.
- En permanente, ouvrir une autre application et tester chacun des trois noms séparément. Vérifier que le panneau apparaît avant la commande après « Lola » seul, puis essayer « Lola, alarme à 15 h 30 » d’une traite. Fermer pendant la dictée et vérifier qu’aucune action ne part. Essayer aussi une conversation sans le nom.
- Verrouiller le téléphone et vérifier que le micro est libéré dans le tableau de bord de confidentialité. Rallumer sans déverrouiller, puis déverrouiller et réessayer. Vérifier également la pause pendant un appel.
- Utiliser « Arrêter » dans la notification et vérifier que l’écoute ne reprend plus. Après arrêt du service par Android ou redémarrage, la relancer manuellement.
- En mode hybride ou permanent, pour un appel, essayer « non », « annule », le silence et une réponse ambiguë. Vérifier qu’aucune application ne s’ouvre. Verrouiller pendant la lecture puis déverrouiller, un « oui » isolé doit rester sans effet.
- Tester l’alarme en mode avion. Vérifier l’absence d’action en cas d’annulation.

Le service au premier plan surveille l’état de l’écran, du verrouillage et du mode audio. La reprise, la consommation et la précision restent à mesurer sur téléphone. L’activité déclare ACTION_ASSIST pour ouvrir l’interface via les raccourcis compatibles.

## Compiler

JDK 17, SDK Android 35, Bash, curl, sha256sum et unzip sous Linux. Définir ANDROID_HOME ou sdk.dir dans local.properties.

```sh
./gradlew testDebugUnitTest assembleDebug
```

Le script model.sh récupère [vosk-model-small-fr-0.22](https://alphacephei.com/vosk/models) et vérifie son SHA-256 avant extraction. [Vosk](https://github.com/alphacep/vosk-api) et le modèle français sont sous licence Apache 2.0. Code de Mentor sous [GPL v3](LICENSE).

Sortie locale dans `app/build/outputs/apk/debug/app-debug.apk`. Le workflow [Actions → Android](https://github.com/ToFpon/mentor-android/actions/workflows/android.yml) conserve l’archive de test `Mentor-debug-arm64` pendant sept jours. Les signatures de débogage peuvent varier entre les exécutions. Aucune publication automatique.

Pour vérifier et compiler la variante de publication, exécuter `./gradlew testReleaseUnitTest lintRelease assembleRelease`. L’APK obtenu dans `app/build/outputs/apk/release/app-release-unsigned.apk` doit être signé avec la clé de publication conservée hors du dépôt avant distribution.

### Signature manuelle sur GitHub

Après autorisation du propriétaire, lancer **Actions → Signature Android → Run workflow** sur `main` avec le tag existant (par exemple `v1.0`). Le workflow vérifie que le commit appartient à l’historique de `main`, teste la variante de publication puis signe l’APK sur une machine distincte. Les secrets GitHub Actions `ANDROID_KEYSTORE_BASE64` (PKCS12 en Base64), `ANDROID_KEYSTORE_PASSWORD` (mot de passe commun au fichier et à la clé) et `ANDROID_KEY_ALIAS` sont réservés à l’étape de signature.

Le workflow contrôle le certificat et fournit un artefact signé pendant sept jours. Toute personne connectée ayant accès au dépôt peut le télécharger. L’ajout de l’APK à une publication GitHub reste manuel et nécessite l’autorisation du propriétaire pour cette version.

Pour joindre le fichier après autorisation explicite, lancer **Joindre un APK signé à une publication existante** sur `main` avec le tag, le numéro d’exécution de la signature et le SHA-256 du fichier APK vérifié. Cette action manuelle ne crée aucune version et ne remplace aucun fichier.
