# Présentation de l'application (ALUM-278)

| Fichier | Contenu |
| --- | --- |
| [`diaporama.md`](diaporama.md) | Diaporama de 12 diapositives (format Marp) : problème, solution, architecture, parcours par rôle, qualité, bilan |
| [`script-video.md`](script-video.md) | Script de narration et ordre des scènes de la vidéo de démonstration (4 minutes) |
| `video-demo.mp4` | Vidéo de démonstration : **à enregistrer** par l'équipe en suivant le script, puis à déposer ici |

## Exporter le diaporama

Le diaporama s'écrit en Markdown et s'exporte avec [Marp](https://marp.app/) :

```bash
npx @marp-team/marp-cli docs/presentation/diaporama.md --pdf
npx @marp-team/marp-cli docs/presentation/diaporama.md --pptx
```

L'extension « Marp for VS Code » affiche l'aperçu en direct.
