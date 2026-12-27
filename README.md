# Nord Buds 3 Pro Control (Material You)

Aplicativo Android nativo em **Kotlin + Jetpack Compose + Material You (Material 3 Dynamic Color)** para controlar todas as opções do **OnePlus Nord Buds 3 Pro (`064414`)** diretamente via Bluetooth Classic RFCOMM (**protocolo OPOv1**), sem precisar do HeyMelody.

## Recursos

- **Material You (Dynamic Color)** no Android 12+ com paleta fallback *Soft Jade* e alternância Claro/Escuro/Sistema
- **Bateria e Encaixe ao vivo** (`0x0106` / `0x0109`): Esquerdo, Direito e Estojo
- **Controle de Ruído (ANC até 49 dB)** (`0x010C` / `0x0404`): Cancelamento (Inteligente / Alto / Moderado / Baixo), Desligado, Transparência e **ANC Personalizado** (`0x0412` / `0x0C`)
- **Sound Master EQ + BassWave™ 2.0 + EQ Personalizado 6 bandas** (`0x0406`, `0x041B`, `0x0418`) + **Golden Sound** (`0x0B`)
- **Controles por Toque** (`0x0108` / `0x0401`) para Esquerdo, Direito, Chamadas e ciclo de ANC ao manter pressionado
- **Chaves de Hardware** (`0x0403`): Detecção Intra-Auricular, Modo Jogo (47 ms), Conexão Dupla (`0x11` + `0x0112`), Áudio Espacial 3D e Alta Qualidade
- **Ferramentas e Análise ao Vivo**: Encontrar Meus Fones (`0x0400`), Teste de Ajuste (`0x0405`) e **Console OPOv1 TX/RX**

## Instalação no Android

1. Baixe o arquivo `NordBuds3Pro-MaterialYou-v1.0.0.apk` na seção **Releases**.
2. Toque no arquivo baixado e permita a instalação de fontes desconhecidas se solicitado.
3. Feche o app **HeyMelody** antes de conectar (o canal RFCOMM `079A` aceita um app por vez).
