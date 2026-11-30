# Article reaction artwork

Original FrameLESS illustrations on a shared 64-unit grid, optically balanced
for the Reader's 36dp icons. The five reactions use a periwinkle thumbs-up,
coral heart, warm moved face, coral angry face and blue sad face. Simple paths,
linear gradients and restrained highlights keep them readable in both themes.

The built-in image generation tool produced [the concept sheet](concept.png)
using [this prompt](concept-prompt.txt). The final SVGs were redrawn as editable
vector geometry; the concept raster is not bundled in the APK. These are
original illustrations, not platform emoji or assets copied from the reference
news app. [Fluent's iconography guidance](https://fluent2.microsoft.design/iconography)
informed small-size simplification and consistency, without reusing its artwork.

SVGs are the source of truth. Export matching native Android vectors with:

```sh
python3 android/artwork/reactions/export_drawables.py
```

The exporter supports this set's paths and user-space linear gradients using
only the Python standard library. It rejects unsupported elements rather than
silently dropping them. Native vectors add no runtime image dependency. Cell
selection and pending treatment continue to come from the app theme.
