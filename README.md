# COSMO PRO 2.0

Paper 26.3 · Java 25 · Maven

## Compilar
`mvn clean package` gera `target/COSMO-PRO-2.0.jar`.
No GitHub: aba Actions → Build CosmoPro → Run workflow → baixar em Artifacts.

## Comandos (permissão cosmopro.admin)
/cosmo info [joia] · donos · dar <joia> <jogador> · transferir <joia> <jogador> · remover <joia> · reload

## Atualizando da versão antiga
Faça backup de plugins/CosmoPro. Os donos são importados do config.yml na primeira execução e os itens antigos são substituídos.

## Regras
- Joias não podem ser largadas nem guardadas; mudam de dono por PvP ou comando.
- Morte por jogador: a joia cai reservada ao assassino por 60 s, depois volta ao dono.
- Outras mortes: volta ao dono no respawn.
