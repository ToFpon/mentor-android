# Comprendre le français parlé dans Mentor

**Proposition à discuter avant de modifier le moteur.** Les trois formulations « Donne-moi la date de naissance de Mozart », « Mozart, il est né quand ? » et « Quelle est la date de naissance de Mozart ? » devraient toutes aboutir à une recherche publique. Une tournure voisine comme « Donne-moi la date de mon prochain rendez-vous » devrait rester sur le téléphone.

## Les décisions à prendre ensemble

| Phrase après activation | Décision en 1.6.0 | Proposition |
|---|---|---|
| Donne-moi la date de naissance de Codex | Aucun résultat | Chercher la date de naissance de Codex |
| Quelle est ma prochaine réunion ? | Web | Garder la demande locale et expliquer la limite actuelle |
| Est-ce que tu peux appeler Julie ? | Web | Préparer l’appel à Julie avec confirmation |
| Cherche comment éteindre la torche | Web | Conserver la recherche, laisser la torche intacte |
| Quel temps de cuisson pour un œuf mollet ? | Météo | Chercher le temps de cuisson |
| Lance une alarme à 7 h | Application | Préparer un réveil à 7 h |
| Ouvre Firefox s’il te plaît | Application « Firefox s’il te plaît » | Ouvrir Firefox |
| Recherche le film Merci pour le chocolat | Web | Préserver le titre entier |
| Navigue vers l’avenue du Port à Brest | Trajet direct | Afficher l’adresse à confirmer |
| Cherche pas ça | Web | Ne rien transmettre |
| Navigue vers Nantes, non Rennes | Destination « Nantes, non Rennes » | Demander quelle ville retenir |
| Est-ce que tu peux ajouter mon rendez-vous médical demain à 14 h ? | Web | Ne rien envoyer sur le Web. Clarifier ce qui manque avant tout enregistrement |

## Deux approches à comparer

**A. Étendre les règles par commande.** Ajouter à chaque commande ses tournures usuelles. La modification reste facile à isoler pour des expressions propres à un domaine, par exemple « huit heures moins le quart ». Les mêmes introductions polies risquent de se retrouver dans dix règles avec des comportements différents.

**B. Reconnaître la tournure, puis interpréter son contenu.** Garder le texte original et repérer les limites du sujet, de la demande et des marques de politesse. Partager les tournures générales entre les commandes. Les mots retirés à tort peuvent faire perdre un nom propre ou une négation.

Je propose de tester B sur les introductions et de garder A pour les règles métier. Le traitement resterait local, après la dictée finale et la vérification du nom. Aucun changement de modèle ni de permission.

1. Conserver le texte source. Relever les formes orales, apostrophes, espaces et traits d’union sur une copie. Prélever les noms, lieux et titres dans l’original.
2. Repérer la portée de la demande. « Cherche comment appeler Paul » demande une recherche. « Tu peux appeler Paul ? » demande un appel. « Cherche pas ça » est un refus. Une correction incertaine suspend l’action.
3. Essayer les commandes spécifiques avant les catégories larges. Un « lance » peut viser un minuteur, un réveil ou une application. « Quel temps » peut introduire une durée.
4. Si la demande semble personnelle ou concerne l’état du téléphone, empêcher le départ automatique vers le navigateur, y compris via le secours météo. En cas de doute, garder le texte modifiable.
5. Pour une question publique identifiable ou une recherche explicite, préparer la requête web. Conserver les protections existantes sur les appels, les adresses, le verrouillage et les heures contradictoires.

**Point ouvert.** Aujourd’hui, une absence de commande donne peu d’information à l’interface. Faut-il distinguer « annuler », « préciser », « fonction locale indisponible » et « inconnu » dès l’analyse ? Réutiliser le panneau existant serait une première étape possible.

## Rejouer les phrases

Le [corpus](../app/src/test/resources/francais-parle.txt) contient 646 formulations écrites pour l’essai, regroupées par thème. Aucune capture vocale. Le [test](../app/src/test/java/fr/tofpon/mentor/FrenchCorpusTest.kt) utilise le 15 décembre 2026 à 22 h et retire la ponctuation finale de dictée. Il appelle directement `Commands.parse` puis lit `Command.quick`. Il ne lance aucune action Android.

Depuis la racine du dépôt avec l’environnement de compilation habituel, exécuter

```sh
./gradlew testDebugUnitTest --tests '*FrenchCorpusTest'
```

Ouvrir la sortie standard de FrenchCorpusTest dans `app/build/reports/tests/testDebugUnitTest/index.html`. Pour comparer deux implémentations sur la même liste, sauvegarder la sortie de référence après le premier essai avec

```sh
python3 -c 'import xml.etree.ElementTree as ET, sys; print(ET.parse(sys.argv[1]).findtext("system-out"), end="")' \
  app/build/test-results/testDebugUnitTest/TEST-fr.tofpon.mentor.FrenchCorpusTest.xml > /tmp/mentor-avant.tsv
```

Après modification, relancer le test et la même extraction vers `/tmp/mentor-apres.tsv`, puis utiliser `diff -u /tmp/mentor-avant.tsv /tmp/mentor-apres.tsv`.

Chaque ligne donne la phrase, la commande, le mode de validation de Mentor et le libellé. « Direct » ne préjuge ni du verrouillage, ni des permissions, ni du succès de l’application cible. Le test de rejeu vérifie la présence et l’unicité des phrases. Les assertions de `preserveMeaning` protègent quelques comportements précis. Les autres résultats restent à juger.

Sur la 1.6.0, 384 phrases sur 646 ne produisent aucune commande. Certaines sont des refus intentionnels. Parmi les commandes produites, certaines visent la mauvaise action. **Le nombre de phrases reconnues ne suffit donc pas pour départager les approches.**

## Premier essai proposé

Commencer par les refus et les questions personnelles, puis essayer « donne-moi », « dis-moi » et « tu peux » sur des paires de phrases. Pour chaque changement, comparer la cible, les paramètres extraits, l’éventuel envoi web et le besoin de confirmation. Transformer chaque décision acceptée en test qui échoue avant correction. Garder des formulations inédites pour un essai à la voix sur le Pixel avant d’élargir aux autres domaines.

## Essai isolé sur les tournures

`SpokenFrenchTrialTest` travaille sur du texte final simulé. Il ne modifie ni la dictée ni le code embarqué. Il propose une reformulation en fonction du début de phrase, puis la passe à `Commands.parse` à la même date et à la même heure que le rejeu de référence. Aucun appel ni accès web n’est lancé.

Les 26 paires de `app/src/test/resources/tournures.tsv` sont des propositions à discuter. Le test vérifie aussi la commande et ses paramètres sur quelques cas, dont « Est-ce que tu peux appeler Julie ? » (appel à confirmer) et « Tu peux chercher comment appeler Julie ? » (recherche). La négation de « Ouvre pas Firefox » doit bloquer l’action, celle de « Cherche Ne me quitte pas » appartient au titre.

Lancer `./gradlew testDebugUnitTest --tests '*SpokenFrenchTrialTest'`. Dans le XML du test, la sortie de `compare` donne les lignes modifiées en quatre colonnes séparées par des tabulations (phrase, libellé initial, texte proposé, libellé obtenu). Un tiret dans la troisième colonne indique une abstention, sans recherche de secours.

Sur les 646 phrases de la 1.6.0, l’essai produit 89 lignes de comparaison. Le libellé ou la présence d’une commande change dans 54 cas, dont 27 passent d’aucune commande à une proposition. Ce décompte ne mesure pas la justesse. Par exemple, « Lance ma playlist du matin » est désormais écarté et « Cherche Plus belle la vie » serait bloqué par la règle sur « plus ». Il reste à distinguer les titres des refus et à protéger les questions personnelles avant tout envoi web. Ne pas brancher cet essai tel quel sur les actions.
