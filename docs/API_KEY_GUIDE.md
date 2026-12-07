# Clash of Clans API Key Guide (Optional) / Guia da Chave da API (Opcional)

> **100% Optional:** All builder, lab, pet, helper, Builder Base, and Road to Max timers work **completely offline** without an API key. Only add a key if you want live **War / CWL** and **Ranked League** tracking (in-app and on home-screen widgets).

---

## 🇧🇷 Como criar e configurar sua chave (Português)

A API oficial do Clash of Clans exige que a chave seja vinculada a um endereço IP fixo. Como celulares trocam de IP constantemente (Wi-Fi / 4G / 5G), o Chief Timer usa o proxy público e gratuito da **RoyaleAPI** (`cocproxy.royaleapi.dev`, IP `45.79.218.79`), exatamente como no projeto original `Kuswaa/clash-timers`.

### Passo a passo
1. Acesse **[developer.clashofclans.com](https://developer.clashofclans.com)** e faça login (ou crie uma conta gratuita).
2. No menu do seu perfil, clique em **My Account** ➔ **Create New Key**.
3. Preencha os campos:
   - **Key Name:** qualquer nome (ex: `ChiefTimer`).
   - **Description:** qualquer descrição (ex: `Android widgets`).
   - **Allowed IP Addresses:** cole exatamente o IP do proxy:
     ```
     45.79.218.79
     ```
4. Clique em **Create Key**, abra a chave criada e copie o **Token**.
5. No **Chief Timer**, vá até a aba **Clash** ➔ **Guerra & Ranqueada**, cole o token no campo da API e toque em **Salvar e Atualizar**.
6. *(Opcional)* Adicione os widgets **Guerra / CWL** e **Liga Ranqueada** na tela inicial do Android e escolha o seu tema preferido.

### Privacidade e Controle
- Sua chave fica salva **apenas localmente** no dispositivo (`online_secret` SharedPreferences) e é enviada somente ao proxy `cocproxy.royaleapi.dev` no cabeçalho `Authorization`.
- Você pode remover a chave a qualquer momento em **Clash → Guerra & Ranqueada → Remover Chave**, interrompendo imediatamente qualquer sincronização em segundo plano.

---

## 🇺🇸 How to create and set up your key (English)

The official Clash of Clans API binds keys to specific IP addresses. Because mobile connections change IPs between Wi-Fi and cellular, Chief Timer routes optional requests through **RoyaleAPI's free public proxy** (`cocproxy.royaleapi.dev`, IP `45.79.218.79`).

### Step-by-step
1. Open **[developer.clashofclans.com](https://developer.clashofclans.com)** and sign in (or register a free account).
2. Go to **My Account** ➔ **Create New Key**.
3. Fill in the form:
   - **Key Name:** anything you like (e.g. `ChiefTimer`).
   - **Description:** anything you like (e.g. `Android widgets`).
   - **Allowed IP Addresses:** enter the RoyaleAPI proxy IP:
     ```
     45.79.218.79
     ```
4. Click **Create Key**, open the new key, and copy its **Token**.
5. In **Chief Timer**, open **Clash** ➔ **War & Ranked**, paste the token, and tap **Save & Refresh**.
6. *(Optional)* Add the **War / CWL** and **Ranked League** widgets to your home screen and pick your preferred theme.

### Privacy & Control
- Your API key is stored **strictly on your device** (`online_secret` SharedPreferences) and sent only to `cocproxy.royaleapi.dev` as the `Authorization` bearer token.
- You can remove the key anytime in **Clash → War & Ranked → Remove Key** to immediately cancel background refreshes and return to 100% offline mode.
