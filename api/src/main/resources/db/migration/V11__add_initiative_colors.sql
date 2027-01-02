alter table initiative
    drop constraint initiative_color_valid,
    add constraint initiative_color_valid check (
        color in (
            'amarelo', 'lima', 'verde', 'turquesa', 'azul', 'roxo', 'rosa', 'marrom', 'terracota',
            'vermelho'));
