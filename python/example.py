from nova_overlay import Overlay

def on_event(event):
    print("EVENTO:", event)

ui = Overlay("Meu painel")
ui.clear()
ui.title("Painel universal")
ui.toggle("vida", "Vida", True, lambda e: print("Vida:", e.get("value")))
ui.slider("vel", "Velocidade", 5, 1, 10, lambda e: print("Vel:", e.get("value")))
ui.button("executar", "Executar script", lambda e: print("Executar!"))
ui.label("info", "Controlado pelo Python")
ui.events(on_event)
ui.show()

input("Painel ativo. Enter para sair...")
