# Reconnaissance locale sur Pixel 8a

## Choix pour Mentor

Conserver Vosk pour « Lola », « Mentor » et « Athéna ». En mode à la demande, le premier candidat à comparer sur le téléphone est le [service de reconnaissance locale Android](https://developer.android.com/reference/android/speech/SpeechRecognizer#createOnDeviceSpeechRecognizer(android.content.Context)). Il permet de tester une autre dictée sans embarquer un second modèle. Vérifier la disponibilité du service et du français installé, puis faire un essai en mode avion. Revenir à Vosk si le service est absent. Éviter la reconnaissance Android générique qui peut transmettre le son à un serveur. Ce service n’est pas conçu pour l’écoute continue.

[Whisper.cpp](https://github.com/ggml-org/whisper.cpp) fournit un exemple Android et accepte des modèles multilingues quantifiés. Un prototype ARM64 pourrait traiter les mêmes échantillons mono à 16 kHz que Vosk après le déclenchement. Prévoir une intégration native, le chargement du modèle à la demande et une normalisation du français écrit (chiffres, « 7h30 », ponctuation). Garder un seul propriétaire du micro. Les scores de Whisper ne sont pas directement comparables aux scores Vosk. Pendant les essais, afficher les propositions sans exécuter les commandes.

| Solution | Stockage du modèle | Intérêt et limites |
| --- | --- | --- |
| [Vosk français 0.22 small](https://alphacephei.com/vosk/models) | Environ 41 Mo en téléchargement | Déjà intégré, écoute en continu, vocabulaire de secours pour les heures |
| Android sur l’appareil | Dépend du service et des langues installées | Prioritaire pour une dictée ponctuelle sur Pixel, disponibilité à vérifier |
| [Whisper Base Q5_1](https://huggingface.co/ggerganov/whisper.cpp/blob/main/ggml-base-q5_1.bin) | 59,7 Mo | Facile à stocker, erreurs sur les durées dans cet essai |
| [Whisper Small Q5_1](https://huggingface.co/ggerganov/whisper.cpp/blob/main/ggml-small-q5_1.bin) | 190,1 Mo | À comparer sur les noms et recherches, mesurer la latence et la mémoire |
| [Parakeet TDT 0.6B v3](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3) | Dépend du format | Français pris en charge, modèle de 600 millions de paramètres, intégration mobile plus lourde à évaluer |

## Essai exploratoire

Douze demandes en français synthétisées une fois avec [Piper, voix Siwis medium](https://huggingface.co/rhasspy/piper-voices/tree/main/fr/fr_FR/siwis/medium), puis transmises à chaque moteur sur ordinateur. Son mono 16 kHz, 200 ms de silence avant et une seconde après. Vosk Python 0.3.45 en dictée libre, sans correction de Mentor. Whisper via pywhispercpp 1.5.1, modèles multilingues Q5_1, langue fr, deux fils de calcul, contexte audio limité à 300, sans historique ni nouvelle tentative à température différente. Les réglages courts peuvent pénaliser Whisper. Les nombres et la ponctuation ci-dessous sont laissés tels que renvoyés.

Cette comparaison porte sur la transcription brute, sans mot d’activation. Les résultats ne mesurent ni la voix de l’utilisateur, ni le micro, ni la latence ou l’autonomie du Pixel. Un premier essai avec une voix eSpeak très artificielle a produit de nombreuses erreurs, y compris avec Vosk. Le choix de la voix compte beaucoup.

| Phrase | Vosk | Whisper Base | Whisper Small |
| --- | --- | --- | --- |
| réveil à sept heures trente | réveil à sept heures trente | Revail à 7h30 | Réveil à 7h30. |
| réveil à six heures quinze | réveil à six heures quinze | Revoy à 6h15 | Réveil à 6h15. |
| alarme à sept heures et demie | alarme à cette heure et demie | Allarme à cet arrêt de mes | Alarm à 7h30 |
| minuteur de cinq minutes | minuteur de cinq minutes | Minuteur de 3 minutes | Minuteur de 5 minutes |
| lance un minuteur de douze minutes | lance un minuteur de douze minutes | Lance un minuteur de 12 minutes | Lance un minuteur de 12 minutes. |
| allume la lampe torche | allume la lampe torche | Allume la lampe torche | Allume la lampe torche. |
| éteins la torche | éteins la torche | Et dans la torche. | Étant la torche. |
| recherche recette de crêpes | recherche recette de crêpes | Rechurch recette de crème | Recherche recette de crêpe. |
| cherche la météo à Saint-Malo | cherche la météo à saint-malo | Charche la métieu à Samalou | Cherche la météo à Samalo. |
| rendez-vous dentiste demain à quatorze heures | rendez-vous dentiste demain à quatorze heures | Rendez-vous dans tiste demain à 14 heures.[MUSIQUE] | Rendez-vous d'antiste demain à 14h. |
| rendez-vous kiné demain à huit heures trente | rendez-vous kiné demain à huit heures trente | Rendez-vous qu'il est demain à 8h30. | Rendez-vous qui n'est demain à 8h30. |
| ouvre Firefox | ouvre firefox | Ouvre FIFA X | Ouvre FIFA X |

Vosk retrouve 11 phrases sur 12 à la casse près. Sur les onze demandes relevant des actions rapides, cinq seulement dépassent le seuil de 0,85 sur chaque mot. Ce choix prudent laisse donc des confirmations même pour certaines transcriptions correctes. Whisper Small a conservé les horaires mais a déformé « kiné », « dentiste » et « Firefox ». Whisper Base a changé cinq minutes en trois. Ces observations ne suffisent pas à classer les moteurs pour une voix réelle.

## Essai à mener sur le Pixel

Comparer Vosk, Android local et Whisper Small avec les mêmes commandes courtes, au calme puis avec un bruit de fond. Compter séparément les mauvaises actions, heures, durées et noms, les abandons et les confirmations évitables. Mesurer le délai entre la fin de parole et l’affichage du résultat, à froid puis à chaud, ainsi que l’impact sur la batterie. Tester aussi le silence et les négations. Ne retenir un nouveau moteur que si la qualité des commandes progresse sans augmenter les déclenchements indésirables.
