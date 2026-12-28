# NOVA

Painel flutuante universal para Android, controlável a partir do Termux ou de qualquer cliente Python local.

## Estrutura

- `android/` app Android com janela sobreposta
- `python/` biblioteca cliente
- `python/example.py` exemplo de uso

## Arquitetura

`Python/Termux -> localhost:8765 -> NOVA -> janela flutuante`

Eventos de interface retornam por `localhost:8766`.

## Uso da biblioteca

```python
from nova_overlay import Overlay

ui = Overlay("Meu painel")
ui.clear()
ui.title("Painel universal")
ui.toggle("vida", "Vida", True)
ui.slider("vel", "Velocidade", 5, 1, 10)
ui.button("executar", "Executar")
ui.label("info", "Controlado pelo Python")
ui.events(lambda event: print(event))
ui.show()
```

O Android precisa da permissão de sobreposição. O projeto foi desenhado para que o conteúdo do painel seja alterado pelo Python sem recompilar o app.
