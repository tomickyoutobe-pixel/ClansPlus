# ClansPlus (Paper 1.21.4, Java 21)

Сборка: `mvn clean package` -> `target/ClansPlus.jar` -> в папку `plugins/` сервера Paper 1.21.4.

Команды: /clan (алиас /c), /cc (клановый чат)
  create [название]  — открывает меню оформления (цвет, жирный, курсив, подчёркнутый, зачёркнутый, градиент 2-3 цвета, свой HEX)
  style              — изменить оформление (лидер)
  delete confirm | invite | accept | deny | leave | kick | promote | demote | transfer
  sethome | home | chat | info | list | top
  war [клан] | war accept | war deny | war status
  admin delete [клан]  (право clans.admin)

Настройки: plugins/ClansPlus/config.yml, данные: clans.yml
