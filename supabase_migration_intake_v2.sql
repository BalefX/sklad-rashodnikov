alter table public.products add column if not exists label_photo_path text not null default '';
alter table public.products add column if not exists product_photo_path text not null default '';

drop function if exists public.add_stock_product(text,text,text,text,text,text,text,text,integer);

create or replace function public.add_stock_product(
 p_name text, p_model text default '', p_manufacturer text default '', p_article text default '',
 p_barcode text default '', p_description text default '', p_label_photo_path text default '',
 p_product_photo_path text default '', p_box_name text default 'Короб 1'
) returns bigint language plpgsql security definer set search_path=public as $func$
declare v_product_id bigint; v_box_id bigint; v_existing bigint;
begin
 if length(trim(coalesce(p_name,'')))=0 then raise exception 'Не указано название'; end if;
 if coalesce(p_article,'')<>'' then
   select id into v_existing from public.products where lower(article)=lower(trim(p_article)) limit 1;
 end if;
 if v_existing is null and coalesce(p_barcode,'')<>'' then
   select id into v_existing from public.products where barcode=trim(p_barcode) limit 1;
 end if;
 if v_existing is not null then
   perform public.move_stock(v_existing,p_box_name,1,'Приход');
   return v_existing;
 end if;
 insert into public.products(name,model,manufacturer,article,barcode,description,label_photo_path,product_photo_path)
 values(trim(p_name),coalesce(p_model,''),coalesce(p_manufacturer,''),trim(coalesce(p_article,'')),trim(coalesce(p_barcode,'')),coalesce(p_description,''),coalesce(p_label_photo_path,''),coalesce(p_product_photo_path,'')) returning id into v_product_id;
 insert into public.boxes(product_id,box_name) values(v_product_id,coalesce(nullif(trim(p_box_name),''),'Без короба')) returning id into v_box_id;
 insert into public.stock_balances(box_id,quantity) values(v_box_id,1);
 insert into public.stock_movements(product_id,box_id,operation,quantity) values(v_product_id,v_box_id,'Приход',1);
 return v_product_id;
end $func$;
revoke all on function public.add_stock_product(text,text,text,text,text,text,text,text,text) from public;
grant execute on function public.add_stock_product(text,text,text,text,text,text,text,text,text) to anon,authenticated;

create or replace function public.delete_stock_product(p_product_id bigint)
returns void language plpgsql security definer set search_path=public as $func$
begin
 delete from public.stock_movements where product_id=p_product_id;
 delete from public.stock_balances where box_id in (select id from public.boxes where product_id=p_product_id);
 delete from public.boxes where product_id=p_product_id;
 delete from public.products where id=p_product_id;
end $func$;
revoke all on function public.delete_stock_product(bigint) from public;
grant execute on function public.delete_stock_product(bigint) to anon,authenticated;
