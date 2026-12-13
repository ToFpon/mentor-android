# Commander une scène Smart Life

Le relais est expérimental. Mentor reconnaît un nom, demande confirmation et envoie un signal Android à MacroDroid. L’automatisation qui commande la scène doit être configurée séparément. Mentor ne se connecte ni au compte Tuya ni au réseau. Il ne connaît pas le résultat sur l’appareil.

## Tester le trajet sur le Pixel

1. Installe et ouvre [MacroDroid](https://play.google.com/store/apps/details?id=com.arlosoft.macrodroid) sur le même téléphone.
2. Dans Mentor → Préférences → Smart Life, ajoute par exemple « salon » puis touche le bouton de la scène et choisis **Copier l’action**.
3. Dans MacroDroid, crée une macro avec le déclencheur **Intent reçu** (Intent Received). Colle la valeur complète dans le champ Action. Laisse les autres champs libres. Ajoute la contrainte téléphone déverrouillé. Commence avec une action qui affiche « Signal salon reçu ». Enregistre et active la macro.
4. Dans Mentor, dicte « Smart Life salon » ou écris cette commande. Confirme. Seul l’affichage du message par MacroDroid prouve que le signal a été reçu. Refais le test en refusant la confirmation, puis écran verrouillé. Aucun message ne doit apparaître.
5. Pour supprimer le lien, touche la scène dans Mentor puis **Retirer de Mentor**. Désactive également la macro correspondante. Recréer une scène produit une nouvelle action à copier.

Le signal est limité au paquet MacroDroid et contient un identifiant aléatoire, sans nom de scène, texte dicté ou mot de passe. Une autre application connaissant cet identifiant pourrait émettre le même signal. Limite ces automatisations à des usages sans risque comme l’éclairage. Évite serrures, portails, alarmes et appareils chauffants.

## Exemple avec Home Assistant et Tuya

Si tu utilises déjà Home Assistant, son [intégration Tuya](https://www.home-assistant.io/integrations/tuya/) permet de relier un compte Smart Life. La disponibilité des scènes et des appareils dépend de leur prise en charge.

1. Crée une scène manuelle dans Smart Life puis vérifie que tu peux la déclencher dans Home Assistant. Si aucune scène n’est disponible, vérifie si la lampe elle-même est pilotable.
2. Dans Home Assistant, crée une automatisation avec un [déclencheur webhook](https://www.home-assistant.io/docs/automation/trigger/#webhook-trigger). Garde la restriction au réseau local, un identifiant aléatoire unique et la méthode POST. Choisis comme action d’activer la scène ou la lampe déjà testée.
3. Dans la macro testée, remplace le message par **Requête HTTP**, méthode POST, vers l’adresse locale de ton instance suivie de `/api/webhook/<identifiant>`. Utilise le Wi-Fi de la maison. Garde cette URL privée et dans MacroDroid uniquement.
4. Lance la macro manuellement et vérifie la lampe. Puis teste de nouveau avec Mentor. Si le signal part mais que rien ne se passe, vérifie le journal de MacroDroid et les traces de l’automatisation.

Ce montage nécessite Home Assistant pour cet exemple. L’installation de Smart Life seule ne suffit pas. Les appels réseau éventuels sont effectués par le relais et l’intégration Tuya. Aucun appareil réel n’a été commandé pendant les tests automatisés de Mentor.
