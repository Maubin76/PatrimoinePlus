"""
Génère l'icône de PatrimoinePlus, style « Ombre longue » (choisi par Mathieu le 2026-12-14, d'après
l'icône de ChessPlus) : carte bancaire crème inclinée, puce et ligne du numéro en creux, ombre plate
à 45° violet sombre, sur un violet désaturé. Trois aplats seulement.

Produit :
- les calques vectoriels de l'icône adaptative d'Android (fond, premier plan, monochrome) et l'icône
  de l'écran de démarrage (tuile et carte, sans ombre : l'ombre s'allonge ensuite à l'écran) ;
- l'icône du PC (desktop/src/main/resources/icone.png, 256 px, tuile aux coins arrondis) et l'icône
  Windows (desktop/icons/patrimoineplus.ico, de 16 à 256 px) ;
- le logo du README (doc/images/logo.png) et l'image de référence (doc/images/icone-ombre-longue.png
  et .svg, carré plein de 1024 px).

La même géométrie est dessinée par ui/components/Logo.kt (logo de l'appli) : garder les constantes
identiques des deux côtés. Rendu par Edge sans fenêtre (headless), sous Windows ; à relancer à la main
seulement : python ci/icone.py
"""
import io
import math
import os
import subprocess
import tempfile

from PIL import Image

kRoot = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
kEdge = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'

# Couleurs : violet désaturé (teinte de #AFA4CE, luminosité 28 %), même teinte 6 points plus sombre, crème.
kViolet = '#3C2E60'
kShadow = '#302749'
kCream = '#F4F2EE'

# Carte, dans le repère 0..100 de la zone visible de l'icône : centre, taille, coins, inclinaison.
kCenter = (47.0, 48.5)
kCardW = 50.0
kCardH = 31.55
kCardR = 2.5
kTilt = -12.0

# Détails en creux, dans le repère de la carte (origine en son centre, avant inclinaison) :
# puce (rectangle) et ligne du numéro (trait de 1,7 d'épaisseur, extrémités droites).
kChip = (-19.0, -6.4, 7.6, 6.0)
kLine = (-19.0, 5.6, 36.0, 1.7)

# Longueur de l'ombre, assez pour sortir du calque de 108 dp.
kShadowLength = 140.0

# Rayon des coins de la tuile (PC, README), en part du côté (le même que le logo : 27 sur 120).
kTileRadius = 0.225


def rotate(inX, inY):
	"""Point de la carte (repère de la carte) dans le repère de l'icône."""
	vA = math.radians(kTilt)
	return (kCenter[0] + inX * math.cos(vA) - inY * math.sin(vA), kCenter[1] + inX * math.sin(vA) + inY * math.cos(vA))


def shadow_points():
	"""Parallélogramme de l'ombre : points d'appui de la carte de part et d'autre de la diagonale, prolongés à 45°."""
	vHalfW = kCardW / 2 - kCardR
	vHalfH = kCardH / 2 - kCardR
	vCenters = [rotate(vX, vY) for vX in (-vHalfW, vHalfW) for vY in (-vHalfH, vHalfH)]
	vN = (1 / math.sqrt(2), -1 / math.sqrt(2))
	vHigh = max(vCenters, key=lambda c: c[0] * vN[0] + c[1] * vN[1])
	vLow = min(vCenters, key=lambda c: c[0] * vN[0] + c[1] * vN[1])
	vP1 = (vHigh[0] + kCardR * vN[0], vHigh[1] + kCardR * vN[1])
	vP2 = (vLow[0] - kCardR * vN[0], vLow[1] - kCardR * vN[1])
	return [vP1, (vP1[0] + kShadowLength, vP1[1] + kShadowLength), (vP2[0] + kShadowLength, vP2[1] + kShadowLength), vP2]


def num(inValue):
	"""Nombre court pour les tracés."""
	return f'{inValue:.3f}'.rstrip('0').rstrip('.')


def shadow_path():
	"""Tracé de l'ombre (repère de l'icône)."""
	vPoints = shadow_points()
	return 'M' + ' L'.join(f'{num(x)},{num(y)}' for x, y in vPoints) + ' Z'


def card_path():
	"""Tracé de la carte aux coins arrondis (repère de la carte)."""
	vW, vH, vR = kCardW / 2, kCardH / 2, kCardR
	return (
		f'M{num(-vW + vR)},{num(-vH)} H{num(vW - vR)} A{num(vR)},{num(vR)} 0 0 1 {num(vW)},{num(-vH + vR)} '
		f'V{num(vH - vR)} A{num(vR)},{num(vR)} 0 0 1 {num(vW - vR)},{num(vH)} H{num(-vW + vR)} '
		f'A{num(vR)},{num(vR)} 0 0 1 {num(-vW)},{num(vH - vR)} V{num(-vH + vR)} A{num(vR)},{num(vR)} 0 0 1 {num(-vW + vR)},{num(-vH)} Z'
	)


def rect_path(inRect):
	"""Tracé d'un rectangle (x, y, largeur, hauteur) à angles vifs."""
	vX, vY, vW, vH = inRect
	return f'M{num(vX)},{num(vY)} H{num(vX + vW)} V{num(vY + vH)} H{num(vX)} Z'


def holes_path():
	"""Détails en creux : puce et ligne du numéro."""
	return rect_path(kChip) + ' ' + rect_path(kLine)


def card_transform():
	"""Place la carte dans le repère de l'icône (SVG)."""
	return f'translate({num(kCenter[0])} {num(kCenter[1])}) rotate({num(kTilt)})'


def svg_scene(inShadow=True):
	"""Fond, ombre et carte dans le repère 0..100 (SVG)."""
	vShadow = f'<path d="{shadow_path()}" fill="{kShadow}"/>' if inShadow else ''
	return (
		f'<rect x="-30" y="-30" width="160" height="160" fill="{kViolet}"/>{vShadow}'
		f'<g transform="{card_transform()}"><path d="{card_path()}" fill="{kCream}"/><path d="{holes_path()}" fill="{kViolet}"/></g>'
	)


def svg(inBody, inSize, inBox='0 0 100 100'):
	"""Document SVG carré de [inSize] pixels."""
	return f'<svg xmlns="http://www.w3.org/2000/svg" width="{inSize}" height="{inSize}" viewBox="{inBox}">{inBody}</svg>'


def tile(inBody):
	"""Scène dans une tuile aux coins arrondis, coins transparents."""
	vR = num(100 * kTileRadius)
	return f'<defs><clipPath id="tuile"><rect width="100" height="100" rx="{vR}" ry="{vR}"/></clipPath></defs><g clip-path="url(#tuile)">{inBody}</g>'


def render(inSvg, inSize):
	"""Rend un SVG en image transparente avec Edge sans fenêtre."""
	with tempfile.TemporaryDirectory() as vDir:
		vHtml = os.path.join(vDir, 'icone.html')
		vPng = os.path.join(vDir, 'icone.png')
		with open(vHtml, 'w', encoding='utf-8') as vFile:
			vFile.write(f'<html><body style="margin:0;background:transparent">{inSvg}</body></html>')
		subprocess.run(
			[
				kEdge, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--default-background-color=00000000',
				f'--screenshot={vPng}', f'--window-size={inSize},{inSize}', 'file:///' + vHtml.replace(os.sep, '/'),
			],
			check=True,
			capture_output=True,
		)
		with Image.open(vPng) as vImage:
			return vImage.convert('RGBA').copy()


def vector(inComment, inSize, inBody):
	"""Dessin vectoriel d'Android de [inSize] dp."""
	return (
		'<?xml version="1.0" encoding="utf-8"?>\n'
		f'<!-- {inComment} Fichier produit par ci/icone.py. -->\n'
		'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
		f'\tandroid:width="{inSize}dp"\n\tandroid:height="{inSize}dp"\n'
		f'\tandroid:viewportWidth="{inSize}"\n\tandroid:viewportHeight="{inSize}">\n'
		f'{inBody}'
		'</vector>\n'
	)


def path(inData, inColor, inIndent, inEvenOdd=False):
	"""Tracé plein d'un dessin vectoriel d'Android."""
	vFill = f'\n{inIndent}\tandroid:fillType="evenOdd"' if inEvenOdd else ''
	return f'{inIndent}<path\n{inIndent}\tandroid:pathData="{inData}"\n{inIndent}\tandroid:fillColor="{inColor}"{vFill} />\n'


def card_group(inIndent, inBody):
	"""Groupe qui place la carte dans le repère de l'icône (Android)."""
	return (
		f'{inIndent}<group android:translateX="{num(kCenter[0])}" android:translateY="{num(kCenter[1])}" android:rotation="{num(kTilt)}">\n'
		f'{inBody}{inIndent}</group>\n'
	)


def frame_group(inOffset, inScale, inBody):
	"""Groupe qui pose le repère 0..100 de l'icône dans le calque (Android)."""
	return f'\t<group android:translateX="{num(inOffset)}" android:translateY="{num(inOffset)}" android:scaleX="{num(inScale)}" android:scaleY="{num(inScale)}">\n{inBody}\t</group>\n'


def argb(inColor):
	"""Couleur #RRGGBB en #FFRRGGBB."""
	return '#FF' + inColor[1:]


def write(inPath, inText):
	"""Écrit un fichier texte en fins de ligne CRLF (comme le dépôt)."""
	with open(os.path.join(kRoot, inPath), 'w', encoding='utf-8', newline='\r\n') as vFile:
		vFile.write(inText)
	print(inPath)


def android():
	"""Calques de l'icône adaptative (zone visible de 72 dp au milieu du calque de 108) et écran de démarrage."""
	vDrawable = os.path.join('app', 'src', 'main', 'res', 'drawable')
	write(os.path.join(vDrawable, 'ic_launcher_background.xml'), vector(
		'Fond de l’icône : violet désaturé, à plat.', 108, path('M0,0 H108 V108 H0 Z', argb(kViolet), '\t')))
	vCard = card_group('\t\t', path(card_path(), argb(kCream), '\t\t\t') + path(holes_path(), argb(kViolet), '\t\t\t'))
	write(os.path.join(vDrawable, 'ic_launcher_foreground.xml'), vector(
		'Premier plan de l’icône, style « ombre longue » : carte bancaire crème inclinée, puce et ligne du numéro en creux, ombre plate à 45° violet sombre.',
		108, frame_group(18, 0.72, path(shadow_path(), argb(kShadow), '\t\t') + vCard)))
	write(os.path.join(vDrawable, 'ic_launcher_monochrome.xml'), vector(
		'Icône à thème : la carte seule, blanche, puce et ligne du numéro évidées, sans ombre.',
		108, frame_group(18, 0.72, card_group('\t\t', path(card_path() + ' ' + holes_path(), '#FFFFFFFF', '\t\t\t', True)))))
	vR = num(156 * kTileRadius)
	vTile = f'M{vR},0 H{num(156 - 156 * kTileRadius)} A{vR},{vR} 0 0 1 156,{vR} V{num(156 - 156 * kTileRadius)} A{vR},{vR} 0 0 1 {num(156 - 156 * kTileRadius)},156 H{vR} A{vR},{vR} 0 0 1 0,{num(156 - 156 * kTileRadius)} V{vR} A{vR},{vR} 0 0 1 {vR},0 Z'
	write(os.path.join(vDrawable, 'splash_logo.xml'), vector(
		'Icône de l’écran de démarrage : la tuile violette et la carte, sans ombre (l’ombre s’allonge ensuite sur l’écran de connexion). 288 × 288 dp, tuile de 156 dp dans le cercle central de 192 dp.',
		288,
		f'\t<group android:translateX="66" android:translateY="66">\n{path(vTile, argb(kViolet), chr(9) * 2)}'
		f'\t\t<group android:scaleX="1.56" android:scaleY="1.56">\n{card_group(chr(9) * 3, path(card_path(), argb(kCream), chr(9) * 4) + path(holes_path(), argb(kViolet), chr(9) * 4))}\t\t</group>\n\t</group>\n'))


def images():
	"""Icône du PC, icône Windows, logo du README et image de référence."""
	vTile = render(svg(tile(svg_scene()), 1024), 1024)
	vTile.resize((256, 256), Image.LANCZOS).save(os.path.join(kRoot, 'desktop', 'src', 'main', 'resources', 'icone.png'))
	print('desktop/src/main/resources/icone.png')
	vTile.save(os.path.join(kRoot, 'desktop', 'icons', 'patrimoineplus.ico'), sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
	print('desktop/icons/patrimoineplus.ico')
	vTile.resize((512, 512), Image.LANCZOS).save(os.path.join(kRoot, 'doc', 'images', 'logo.png'))
	print('doc/images/logo.png')
	vReference = svg(svg_scene(), 1024)
	write(os.path.join('doc', 'images', 'icone-ombre-longue.svg'), vReference + '\n')
	render(vReference, 1024).save(os.path.join(kRoot, 'doc', 'images', 'icone-ombre-longue.png'))
	print('doc/images/icone-ombre-longue.png')


def main():
	"""Toutes les déclinaisons de l'icône."""
	android()
	images()


if __name__ == '__main__':
	main()
